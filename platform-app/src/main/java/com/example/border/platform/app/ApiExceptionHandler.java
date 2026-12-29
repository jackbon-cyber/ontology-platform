package com.example.border.platform.app;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/**
 * 统一把异常转成可读的 JSON 错误体。
 *
 * <p>为什么需要：Spring 自 2.3 起默认不把异常消息写进响应体（{@code server.error.include-message=never}），
 * 于是 400/409 只剩一个状态码，调用方无法知道是哪个字段或哪个标识出了问题。
 * 这里显式返回 {@code message}，但只对业务异常生效，避免把堆栈细节泄露给客户端。
 */
@RestControllerAdvice
public class ApiExceptionHandler {

  /**
   * 处理带状态码的业务异常。
   *
   * @param exception 业务异常
   * @return 含状态码与消息的响应
   */
  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Map<String, Object>> handleStatusException(ResponseStatusException exception) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("status", exception.getStatusCode().value());
    body.put("message", exception.getReason() == null ? "" : exception.getReason());
    return ResponseEntity.status(exception.getStatusCode()).body(body);
  }

  /**
   * 处理非法参数。
   *
   * @param exception 参数异常
   * @return 400 与消息
   */
  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException exception) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("status", HttpStatus.BAD_REQUEST.value());
    body.put("message", exception.getMessage() == null ? "" : exception.getMessage());
    return ResponseEntity.badRequest().body(body);
  }

  /**
   * 处理跨租户与安全校验失败。
   *
   * @param exception 安全异常
   * @return 403 与拒绝原因
   */
  @ExceptionHandler(SecurityException.class)
  public ResponseEntity<Map<String, Object>> handleSecurityException(SecurityException exception) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("status", HttpStatus.FORBIDDEN.value());
    body.put("message", exception.getMessage() == null ? "" : exception.getMessage());
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
  }
}
