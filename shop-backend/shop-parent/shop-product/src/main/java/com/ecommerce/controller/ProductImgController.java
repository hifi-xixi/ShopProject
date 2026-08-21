package com.ecommerce.controller;

import com.ecommerce.entity.Product;
import com.ecommerce.mapper.ProductMapper;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 商品图片生成接口
 *
 * <p>测试数据的商品图是外部占位图服务（dummyimage.com），外网不通时会挂；
 * 本接口按商品名称在服务端实时画一张 PNG，作为稳定可用的商品图。
 * 前端 {@code productImgUrl()} 对「外链 / 无图」的商品统一走这里，保证所有页面都有图。</p>
 *
 * <p>URL：GET /shop/product/img/{pid}（公开接口，网关白名单已放行）</p>
 */
@RestController
@RequestMapping("/shop/product")
public class ProductImgController {

    private static final int W = 400;
    private static final int H = 400;
    /** 每行最多几个汉字 */
    private static final int MAX_PER_LINE = 12;

    private final ProductMapper productMapper;
    /** pid -> png bytes，同 pid 只画一次，避免反复生成 */
    private final ConcurrentHashMap<Long, byte[]> cache = new ConcurrentHashMap<>();

    public ProductImgController(ProductMapper productMapper) {
        this.productMapper = productMapper;
    }

    @GetMapping("/img/{pid}")
    public ResponseEntity<byte[]> img(@PathVariable Long pid) {
        byte[] png = cache.computeIfAbsent(pid, this::render);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
                .body(png);
    }

    private byte[] render(Long pid) {
        Product p = productMapper.selectById(pid);
        String name = (p == null || p.getPname() == null || p.getPname().isBlank()) ? "平台商品" : p.getPname();
        String sub = p == null ? "" : p.getSubName();

        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            // 背景：按 pid 生成稳定渐变（同商品颜色固定，不会每次闪烁）
            Color base = Color.getHSBColor((pid * 0.618f) % 1.0f, 0.55f, 0.68f);
            g.setPaint(new GradientPaint(0, 0, base, W, H, base.darker()));
            g.fillRect(0, 0, W, H);

            // 左上角「电商平台」角标
            g.setColor(new Color(255, 255, 255, 90));
            g.fillRoundRect(26, 26, 96, 30, 15, 15);
            g.setColor(Color.WHITE);
            g.setFont(zhFont(Font.BOLD, 15));
            g.drawString("电商平台", 40, 47);

            // 商品名：居中，最多两行
            g.setFont(zhFont(Font.BOLD, 30));
            List<String> lines = wrapText(name);
            int lineHeight = 42;
            int startY = H / 2 - (lines.size() - 1) * lineHeight / 2;
            FontMetrics fm = g.getFontMetrics();
            for (int i = 0; i < lines.size(); i++) {
                int x = (W - fm.stringWidth(lines.get(i))) / 2;
                g.drawString(lines.get(i), x, startY + i * lineHeight + fm.getAscent());
            }

            // 副标题（小字，在商品名下方）
            if (sub != null && !sub.isBlank()) {
                g.setFont(zhFont(Font.PLAIN, 16));
                FontMetrics fm2 = g.getFontMetrics();
                String s = sub.length() > 18 ? sub.substring(0, 18) + "…" : sub;
                int x = (W - fm2.stringWidth(s)) / 2;
                g.setColor(new Color(255, 255, 255, 200));
                g.drawString(s, x, startY + (lines.size() - 1) * lineHeight + fm.getAscent() + 48);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (Exception e) {
            // 极端情况兜底：返回一张纯色图，不让页面破图
            try {
                BufferedImage fallback = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
                Graphics2D fg = fallback.createGraphics();
                fg.setColor(baseColor(pid));
                fg.fillRect(0, 0, W, H);
                fg.dispose();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageIO.write(fallback, "png", out);
                return out.toByteArray();
            } catch (Exception ignore) {
                return new byte[0];
            }
        } finally {
            g.dispose();
        }
    }

    /** 优先用中文友好字体，找不到就用逻辑字体，保证 Windows/Linux/macOS 都能画出中文 */
    private Font zhFont(int style, int size) {
        // 覆盖各系统常见中文字体族名（含实际安装名，如 Windows 的 YaHei UI / Noto Sans SC）
        String[] prefer = {
                "Microsoft YaHei UI", "Microsoft YaHei", "Noto Sans SC", "Noto Sans CJK SC",
                "PingFang SC", "SimHei", "SimSun", "Microsoft JhengHei", "SimSun-ExtB"
        };
        Set<String> avail = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String n : prefer) {
            if (avail.contains(n)) return new Font(n, style, size);
        }
        return new Font(Font.SANS_SERIF, style, size);
    }

    /** 商品名最多 24 字，超长截断；按 MAX_PER_LINE 拆成最多两行 */
    private List<String> wrapText(String s) {
        String text = (s == null ? "" : s.trim());
        if (text.length() > MAX_PER_LINE * 2) {
            text = text.substring(0, MAX_PER_LINE * 2) + "…";
        }
        List<String> lines = new ArrayList<>();
        lines.add(text.substring(0, Math.min(MAX_PER_LINE, text.length())));
        if (text.length() > MAX_PER_LINE) {
            lines.add(text.substring(MAX_PER_LINE));
        }
        return lines;
    }

    private Color baseColor(Long pid) {
        return Color.getHSBColor((pid * 0.618f) % 1.0f, 0.55f, 0.68f);
    }
}
