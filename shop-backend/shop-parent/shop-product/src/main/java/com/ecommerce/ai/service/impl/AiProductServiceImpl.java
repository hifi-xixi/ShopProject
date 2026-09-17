package com.ecommerce.ai.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecommerce.ai.config.AiProperties;
import com.ecommerce.ai.service.IAiProductService;
import com.ecommerce.ai.vo.AiProductDraftVo;
import com.ecommerce.entity.Category;
import com.ecommerce.entity.Product;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.CategoryMapper;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.vo.ProductVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.content.Media;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeTypeUtils;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * 商品的 AI 能力实现
 *
 * <p><b>失败隔离</b>是这里的核心设计约束：向量化要下载模型、要连 ES、要调外部接口，
 * 任何一环出问题都不允许影响「新增/修改商品」这个主流程，也不允许让商品服务起不来。
 * 因此：写向量的方法吞异常只记日志（并统一由 {@code ProductVectorSyncListener} 在商品事务
 * 提交后异步调用，见方法注释）；读向量的方法把异常翻译成可读的业务异常返回给前端，
 * 而不是 500 堆栈。</p>
 */
@Slf4j
@Service
public class AiProductServiceImpl implements IAiProductService {

    /** 送进模型前，图片最大字节数（防止误传大文件把内存打爆） */
    private static final long MAX_IMAGE_BYTES = 10 * 1024 * 1024L;

    /** 提示词里最多列多少个候选类目 */
    private static final int MAX_CATEGORY_CANDIDATES = 100;

    /** 向量文本里 detail 参与的最大长度（向量化不需要全文） */
    private static final int VECTOR_DETAIL_MAX_LEN = 500;

    private final ChatClient visionChatClient;
    private final VectorStore vectorStore;
    private final ProductMapper productMapper;
    private final CategoryMapper categoryMapper;
    private final AiProperties aiProperties;

    /** 全量重建向量的并发闸门，防止重复点击导致模型额度被瞬间打光 */
    private final AtomicBoolean reindexing = new AtomicBoolean(false);

    public AiProductServiceImpl(@Lazy @Qualifier("visionChatClient") ChatClient visionChatClient,
                               @Lazy VectorStore vectorStore,
                               ProductMapper productMapper,
                               CategoryMapper categoryMapper,
                               AiProperties aiProperties) {
        this.visionChatClient = visionChatClient;
        this.vectorStore = vectorStore;
        this.productMapper = productMapper;
        this.categoryMapper = categoryMapper;
        this.aiProperties = aiProperties;
    }

    // ==================== 图片生成商品详情 ====================

    @Override
    public AiProductDraftVo generateDraftFromImage(String img) {
        AiProperties.Vision vision = aiProperties.getVision();
        ensureAiEnabled();
        if (!vision.isEnabled()) {
            throw new BusinessException("图片生成商品详情功能已关闭（shop.ai.vision.enabled=false）");
        }
        if (!StringUtils.hasText(vision.getApiKey())) {
            throw new BusinessException("视觉模型未配置，请设置环境变量 ZHIPU_API_KEY 后重试"
                    + "（该功能需要智谱 Key，glm-4v-flash 目前免费）");
        }
        if (!StringUtils.hasText(img)) {
            throw new BusinessException("请先上传商品图片");
        }

        String url = toFullImageUrl(img);
        byte[] bytes = downloadImage(url);

        // 候选类目：只给叶子类目，并让模型从中选真实 id，避免它编造一个不存在的 categoryId
        List<Category> leaves = listLeafCategories();
        String prompt = buildVisionPrompt(leaves);

        try {
            Media media = new Media(MimeTypeUtils.parseMimeType(detectMimeType(url)),
                    new ByteArrayResource(bytes));
            AiProductDraftVo draft = visionChatClient.prompt()
                    .user(u -> u.text(prompt).media(media))
                    .call()
                    .entity(AiProductDraftVo.class);

            if (draft == null) {
                throw new BusinessException("模型没有返回有效内容，请换张更清晰的图片重试");
            }
            normalizeDraft(draft, leaves);
            return draft;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("图片生成商品详情失败 img=" + img, e);
            throw new BusinessException("AI 生成失败：" + brief(e));
        }
    }

    /**
     * 校正模型返回的类目：只接受候选列表里真实存在的 id，其余一律置空由商家自己选
     */
    private void normalizeDraft(AiProductDraftVo draft, List<Category> leaves) {
        if (draft.getCategoryId() != null) {
            Category matched = leaves.stream()
                    .filter(c -> c.getCid().equals(draft.getCategoryId()))
                    .findFirst()
                    .orElse(null);
            if (matched == null) {
                log.warn("视觉模型返回了不存在的 candidateId=" + draft.getCategoryId() + "，已丢弃");
                draft.setCategoryId(null);
                draft.setCategoryName(null);
            } else {
                draft.setCategoryName(matched.getCname());
            }
        }
        if (draft.getSellingPoints() == null) {
            draft.setSellingPoints(new ArrayList<>());
        }
        if (draft.getSpecNames() == null) {
            draft.setSpecNames(new ArrayList<>());
        }
        if (draft.getBrandName() == null) {
            draft.setBrandName("");
        }
    }

    /**
     * 提示词：把「能推断什么、不能编什么」讲清楚，并给出真实类目候选
     */
    private String buildVisionPrompt(List<Category> leaves) {
        String candidates = leaves.stream()
                .limit(MAX_CATEGORY_CANDIDATES)
                .map(c -> c.getCid() + ":" + c.getCname())
                .collect(Collectors.joining("、"));

        return """
                你是电商平台的资深商品运营。请仔细观察这张商品图片，为它生成上架用的商品信息。

                硬性要求：
                1. 只依据图片中真实可见的信息推断，看不清或判断不出来的，宁可留空也不要编造。
                2. pname：商品标题，20 字以内，尽量包含「品牌 + 品类 + 关键属性」。
                3. subName：一句话卖点副标题，30 字以内，要有吸引力但不夸大。
                4. brandName：只有图中出现明确品牌标识时才填，否则填空字符串。
                5. detail：商品详情文案，200-400 字，分成 3-4 段，依次介绍外观设计、材质或功能、
                   适用场景、核心卖点。用纯文本，不要 Markdown 标记。
                6. sellingPoints：3-5 个卖点短语，每个不超过 10 字。
                7. specNames：建议的规格维度名，只能取图片能判断出的维度（例如颜色、尺码、容量、口味），
                   最多 3 个；判断不出来就给空数组。
                8. categoryId：必须从下面这份候选类目里挑一个最匹配的 id，绝对不要自己编造 id：

                候选类目（id:名称）：
                %s
                """.formatted(candidates.isBlank() ? "（暂无类目数据，categoryId 留空）" : candidates);
    }

    /**
     * 叶子类目：没有任何其他类目以它为父类的那些类目
     */
    private List<Category> listLeafCategories() {
        List<Category> all = categoryMapper.selectList(null);
        if (all == null || all.isEmpty()) {
            return List.of();
        }
        Set<Long> parentIds = all.stream()
                .map(Category::getPid)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));
        return all.stream()
                .filter(c -> c.getCid() != null && !parentIds.contains(c.getCid()))
                .toList();
    }

    /**
     * 把前端传来的七牛 key 拼成完整 URL
     *
     * <p>如果传来的是完整 URL，会校验它的域名必须是配置的七牛域名。
     * 因为服务端会代发这个请求，若不校验，任何人都能借这个接口让服务器去请求任意地址
     * （盲 SSRF：可以拿它探测内网存活、触发内网 GET）。</p>
     */
    private String toFullImageUrl(String img) {
        String trimmed = img.trim();
        String domain = aiProperties.getVision().getOssDomain();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            String allowedHost = hostOf(domain);
            if (!StringUtils.hasText(allowedHost)) {
                throw new BusinessException("后端未配置七牛访问域名（shop.ai.vision.oss-domain），无法校验图片地址");
            }
            if (!allowedHost.equalsIgnoreCase(hostOf(trimmed))) {
                throw new BusinessException("只允许使用本站图床的图片（" + allowedHost + "），请在页面上传后再试");
            }
            return trimmed;
        }
        if (!StringUtils.hasText(domain)) {
            throw new BusinessException("后端未配置七牛访问域名（shop.ai.vision.oss-domain），无法读取图片");
        }
        return StrUtil.removeSuffix(domain.trim(), "/") + "/" + StrUtil.removePrefix(trimmed, "/");
    }

    /**
     * 取 URL 的 host，解析不出来返回 null
     */
    private String hostOf(String url) {
        if (!StringUtils.hasText(url)) {
            return null;
        }
        try {
            return URI.create(url.trim()).getHost();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 下载图片：显式超时 + 边读边限长
     *
     * <p>两个必须点：</p>
     * <ul>
     *   <li><b>必须显式设超时</b>：Hutool 的全局默认超时是 -1（永不超时），
     *       不设的话一条恶意/慢速请求就能长期占住一个 Tomcat 线程。</li>
     *   <li><b>限长必须边读边判</b>：先全量下载再比较大小是没用的——
     *       响应体早就整块进堆了，挡不住内存被打爆。所以这里读流时逐块累加判断。</li>
     * </ul>
     */
    private byte[] downloadImage(String url) {
        int timeoutMs = Math.max(1, aiProperties.getVision().getTimeoutSeconds()) * 1000;
        try (HttpResponse response = HttpRequest.get(url).timeout(timeoutMs).execute()) {
            if (!response.isOk()) {
                log.error("下载商品图片失败 url=" + url + " HTTP " + response.getStatus());
                throw new BusinessException("图片下载失败（HTTP " + response.getStatus() + "）");
            }
            // 服务端声明了长度就提前拒绝，省掉一次无用的读取
            if (response.contentLength() > MAX_IMAGE_BYTES) {
                throw new BusinessException("图片过大（超过 10MB），请压缩后再试");
            }
            byte[] bytes = readAtMost(response.bodyStream(), MAX_IMAGE_BYTES);
            if (bytes.length == 0) {
                throw new BusinessException("图片内容为空，请重新上传");
            }
            return bytes;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("下载商品图片失败 url=" + url, e);
            throw new BusinessException("图片下载失败，请确认图片地址可公网访问");
        }
    }

    /**
     * 最多读 max 字节，超出直接报错（不把多余的读进内存）
     */
    private byte[] readAtMost(InputStream in, long max) throws IOException {
        if (in == null) {
            throw new BusinessException("图片内容为空，请重新上传");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(16 * 1024);
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (out.size() + n > max) {
                throw new BusinessException("图片过大（超过 10MB），请压缩后再试");
            }
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    /**
     * 按 URL 后缀猜图片类型，猜不到按 jpeg 处理
     */
    private String detectMimeType(String url) {
        String ext = FileUtil.extName(url);
        if (ext == null) {
            return "image/jpeg";
        }
        return switch (ext.toLowerCase()) {
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "gif" -> "image/gif";
            case "bmp" -> "image/bmp";
            default -> "image/jpeg";
        };
    }

    // ==================== 向量化与推荐 ====================

    @Override
    public void syncVector(Long pid) {
        try {
            Product p = productMapper.selectById(pid);
            if (p == null || p.getStatus() == null || p.getStatus() != 1) {
                // 下架或已删除：清掉向量，避免推荐里出现买不到的商品
                vectorStore.delete(List.of(String.valueOf(pid)));
                return;
            }
            String text = buildVectorText(p);
            if (!StringUtils.hasText(text)) {
                log.warn("商品文本为空，跳过向量化 pid=" + pid);
                return;
            }
            Document doc = new Document(String.valueOf(pid), text, buildMetadata(p));
            vectorStore.add(List.of(doc));
            log.info("商品向量同步完成 pid=" + pid);
        } catch (Exception e) {
            // 向量化失败只影响推荐召回，绝不能反过来影响商品主流程
            log.error("商品向量同步失败 pid=" + pid + "（不影响商品新增/修改，可调用 /ai/reindex 兜底）", e);
        }
    }

    @Override
    public void deleteVector(Long pid) {
        try {
            vectorStore.delete(List.of(String.valueOf(pid)));
        } catch (Exception e) {
            log.error("商品向量删除失败 pid=" + pid, e);
        }
    }

    @Override
    public int reindexAll() {
        ensureAiEnabled();
        // 全量重建会调用 N 次模型接口、耗时且费额度。本项目目前没有角色体系，
        // 任何登录用户都能调这个接口，所以至少要挡住「重复点击/并发触发」这一层。
        if (!reindexing.compareAndSet(false, true)) {
            throw new BusinessException("向量重建正在进行中，请稍后再试");
        }
        try {
            return doReindex();
        } finally {
            reindexing.set(false);
        }
    }

    private int doReindex() {
        List<Product> products = productMapper.selectList(new LambdaQueryWrapper<Product>()
                .eq(Product::getStatus, 1));
        if (products.isEmpty()) {
            return 0;
        }
        List<Document> docs = new ArrayList<>();
        for (Product p : products) {
            String text = buildVectorText(p);
            if (StringUtils.hasText(text)) {
                docs.add(new Document(String.valueOf(p.getPid()), text, buildMetadata(p)));
            }
        }
        if (docs.isEmpty()) {
            return 0;
        }
        try {
            // 分批写入，避免单次请求体过大
            int batch = 100;
            for (int i = 0; i < docs.size(); i += batch) {
                vectorStore.add(docs.subList(i, Math.min(i + batch, docs.size())));
            }
            log.info("商品向量全量重建完成，共 " + docs.size() + " 条");
            return docs.size();
        } catch (Exception e) {
            log.error("商品向量全量重建失败", e);
            throw new BusinessException("向量重建失败：" + brief(e));
        }
    }

    @Override
    public List<ProductVo> recommend(Long pid, Integer size) {
        ensureAiEnabled();
        Product self = productMapper.selectById(pid);
        if (self == null) {
            throw new BusinessException("商品不存在");
        }
        int topK = size == null || size < 1 ? aiProperties.getRecommend().getTopK() : Math.min(size, 20);
        // 多召回一些，因为要去掉自己、还要剔除已下架的
        List<Product> hits = vectorSearch(buildVectorText(self), topK + 5);
        List<ProductVo> result = new ArrayList<>();
        for (Product p : hits) {
            if (p.getPid().equals(pid)) {
                continue;
            }
            result.add(toVo(p));
            if (result.size() >= topK) {
                break;
            }
        }
        return result;
    }

    @Override
    public List<ProductVo> semanticSearch(String query, int topK) {
        ensureAiEnabled();
        if (!StringUtils.hasText(query)) {
            return List.of();
        }
        return vectorSearch(query, topK).stream().map(this::toVo).toList();
    }

    /**
     * 语义检索公共逻辑：向量召回 → 回数据库补齐并过滤掉已下架的商品
     *
     * <p>为什么要回表：向量库里存的是文档快照，可能滞后于商品表
     * （比如商品刚被下架但向量还没删干净），用数据库的当前状态做最终把关。</p>
     */
    private List<Product> vectorSearch(String query, int topK) {
        if (!StringUtils.hasText(query)) {
            return List.of();
        }
        List<Document> docs;
        try {
            docs = vectorStore.similaritySearch(SearchRequest.builder()
                    .query(query)
                    .topK(Math.max(1, topK))
                    .similarityThreshold(aiProperties.getRecommend().getSimilarityThreshold())
                    .build());
        } catch (Exception e) {
            log.error("向量检索失败", e);
            throw new BusinessException("智能推荐暂时不可用：" + brief(e));
        }
        if (docs == null || docs.isEmpty()) {
            return List.of();
        }
        List<Long> pids = docs.stream()
                .map(d -> {
                    try {
                        return Long.valueOf(d.getId());
                    } catch (NumberFormatException ex) {
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .toList();
        if (pids.isEmpty()) {
            return List.of();
        }
        Map<Long, Product> map = productMapper.selectList(new LambdaQueryWrapper<Product>()
                        .in(Product::getPid, pids)
                        .eq(Product::getStatus, 1))
                .stream()
                .collect(Collectors.toMap(Product::getPid, p -> p, (a, b) -> a));
        // 按向量相似度顺序输出
        List<Product> ordered = new ArrayList<>();
        for (Long id : pids) {
            Product p = map.get(id);
            if (p != null) {
                ordered.add(p);
            }
        }
        return ordered;
    }

    /**
     * 参与向量化的文本：名称权重最高所以放最前，detail 截断避免稀释语义
     */
    private String buildVectorText(Product p) {
        StringBuilder sb = new StringBuilder();
        if (StringUtils.hasText(p.getPname())) {
            sb.append(p.getPname()).append(' ');
        }
        if (StringUtils.hasText(p.getSubName())) {
            sb.append(p.getSubName()).append(' ');
        }
        if (StringUtils.hasText(p.getBrandName())) {
            sb.append(p.getBrandName()).append(' ');
        }
        if (StringUtils.hasText(p.getCategoryName())) {
            sb.append(p.getCategoryName()).append(' ');
        }
        if (StringUtils.hasText(p.getDetail())) {
            String detail = p.getDetail();
            sb.append(detail.length() > VECTOR_DETAIL_MAX_LEN
                    ? detail.substring(0, VECTOR_DETAIL_MAX_LEN) : detail);
        }
        return sb.toString().trim();
    }

    private Map<String, Object> buildMetadata(Product p) {
        Map<String, Object> meta = new HashMap<>();
        meta.put("pid", p.getPid());
        if (p.getPname() != null) {
            meta.put("pname", p.getPname());
        }
        return meta;
    }

    private ProductVo toVo(Product p) {
        ProductVo vo = new ProductVo();
        BeanUtil.copyProperties(p, vo);
        return vo;
    }

    // ==================== 私有工具 ====================

    private void ensureAiEnabled() {
        if (!aiProperties.isEnabled()) {
            throw new BusinessException("AI 功能未开启（shop.ai.enabled=false）");
        }
    }

    /**
     * 异常信息精简：底层报错常常很长（含 URL、堆栈上下文），
     * 截断后再返回给前端，既给到关键原因又不至于把内部细节全暴露出去
     */
    private String brief(Exception e) {
        String msg = e.getMessage();
        if (msg == null || msg.isBlank()) {
            return e.getClass().getSimpleName();
        }
        return msg.length() > 200 ? msg.substring(0, 200) + "..." : msg;
    }
}
