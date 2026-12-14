package demo.lowcode.platform.controller;

import demo.lowcode.platform.business.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;
import java.net.URI;
import demo.lowcode.platform.entity.UserResourceRel;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/user-resources")
public class UserResourceController {
    private final UserResourceBusiness business;
    private final PermissionDirectory directory;
    private final ResourcePermissions permissions;

    public UserResourceController(UserResourceBusiness business, PermissionDirectory directory, ResourcePermissions permissions) {
        this.business = business;
        this.directory = directory;
        this.permissions = permissions;
    }

    @ModelAttribute
    public void authorize(@CookieValue(name="caf_web_session", required=false) String session,
                          HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        String origin = request.getHeader("Origin");
        if ("cross-site".equals(request.getHeader("Sec-Fetch-Site")) ||
                (origin != null && !request.getServerName().equalsIgnoreCase(URI.create(origin).getHost())))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        directory.requireAdmin(session);
    }

    @GetMapping("/users")
    public List<PermissionDirectory.User> users(@CookieValue("caf_web_session") String session,
            @RequestParam(defaultValue="") String keyword) {
        return directory.users(session, keyword);
    }

    @GetMapping("/permissions")
    public Map<String,Object> read(@CookieValue("caf_web_session") String session, @RequestParam String userId) {
        directory.requireUser(session,userId);
        return Map.of("selection",permissions.read(userId),"devices",directory.devices());
    }

    @PutMapping("/permissions")
    public ResourcePermissions.Selection save(@CookieValue("caf_web_session") String session,
            @RequestParam String userId, @RequestBody ResourcePermissions.Change change) {
        directory.requireUser(session,userId);
        return permissions.save(userId,change,directory.devices());
    }

    @GetMapping
    public List<UserResourceRel> list(@RequestParam String userId) {
        return business.list(userId);
    }

    @PostMapping
    public void bind(@RequestBody UserResourceRel relation) {
        business.bindExisting(relation);
    }

    @DeleteMapping
    public void unbind(@RequestParam String userId, @RequestParam String resourceType, @RequestParam Long resourceId) {
        business.unbind(userId, resourceType, resourceId);
    }
}
