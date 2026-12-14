package demo.lowcode.platform.controller;

import demo.lowcode.platform.business.ResourcePermissions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
public class DeviceScopeController {
    private final ResourcePermissions permissions;
    private final String key;

    public DeviceScopeController(ResourcePermissions permissions, @Value("${permissions.service-key:}") String key) {
        this.permissions = permissions;
        this.key = key;
    }

    @GetMapping("/internal/device-scope")
    public ResourcePermissions.Scope scope(@RequestParam String userId,
            @RequestHeader(value="X-Device-Service", defaultValue="") String supplied) {
        if (key.isBlank() || !MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8),supplied.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (userId.isBlank() || userId.length()>128) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return permissions.scope(userId.trim());
    }
}
