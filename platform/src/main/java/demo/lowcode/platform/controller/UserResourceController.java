package demo.lowcode.platform.controller;

import demo.lowcode.platform.business.UserResourceBusiness;
import demo.lowcode.platform.entity.UserResourceRel;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@CrossOrigin
@RequestMapping("/user-resources")
public class UserResourceController {
    private final UserResourceBusiness business;

    public UserResourceController(UserResourceBusiness business) {
        this.business = business;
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
