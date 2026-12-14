package com.ieltspath.apigateway.monitoring;
import com.ieltspath.search.InvalidSearchException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;
@RestControllerAdvice(assignableTypes=MonitoringSearchController.class)
public class MonitoringSearchErrors {
    @ExceptionHandler(InvalidSearchException.class)
    public ResponseEntity<Map<String,Object>> invalid(InvalidSearchException error) {
        return ResponseEntity.badRequest().body(Map.of("status",400,"message",error.getMessage(),"code",error.code(),"details",Map.of("code",error.code())));
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String,Object>> unavailable(ResponseStatusException error) {
        String message=error.getStatusCode().value()==400?"Tham số tìm kiếm không hợp lệ.":error.getReason();
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("status",error.getStatusCode().value(),"message",message==null?"Không đọc được dữ liệu giám sát.":message));
    }
}
