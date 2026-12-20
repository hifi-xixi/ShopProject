package com.ecommerce.exception;

import com.ecommerce.util.R;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 全局异常处理器（统一返回 {@link R}）
 *
 * <p>约定：成功 HTTP 200 + code=200；业务失败 HTTP 400 + code=400（msg 为原因）；服务器错误 HTTP 500。</p>
 *
 * <ul>
 *     <li>BusinessException          → 业务失败，HTTP 400</li>
 *     <li>MethodArgumentNotValidException → 参数校验失败（@Valid），HTTP 400</li>
 *     <li>DuplicateKeyException      → 唯一键冲突（领券幂等兜底），HTTP 400，提示"已领取"</li>
 *     <li>其它异常                   → 服务器错误，HTTP 500</li>
 * </ul>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 业务异常：提示信息直接返回给前端，状态码 400
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<R<Void>> handleBusiness(BusinessException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(R.error(400, e.getMessage()));
    }

    /**
     * @Valid 参数校验失败：取第一个字段的错误提示
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<R<Void>> handleValid(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(er -> er.getDefaultMessage())
                .orElse("参数不合法");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(R.error(400, msg));
    }

    @ExceptionHandler({MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    public ResponseEntity<R<Void>> handleBadRequest(Exception e) {
        String msg = "请求参数不合法";
        if (e instanceof MissingServletRequestParameterException ex) {
            msg = "缺少必要参数：" + ex.getParameterName();
        } else if (e instanceof MethodArgumentTypeMismatchException ex) {
            msg = "参数格式不正确：" + ex.getName();
        } else if (e instanceof HttpMessageNotReadableException) {
            msg = "请求体格式不正确";
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(R.error(400, msg));
    }

    /**
     * 唯一键冲突：并发下两个请求同时领同一张券，数据库唯一键(uid,cid)兜底，只放行一个
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<R<Void>> handleDuplicate(DuplicateKeyException e) {
        log.warn("唯一键冲突");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(R.error(400, "你已经领过这张券了"));
    }

    /**
     * 兜底异常：真正的服务器 bug，打印完整堆栈，前端只看到一句话，状态码 500
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<R<Void>> handleOther(Exception e) {
        log.error("服务器异常", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(R.error(500, "服务器开小差了，请稍后再试"));
    }
}
