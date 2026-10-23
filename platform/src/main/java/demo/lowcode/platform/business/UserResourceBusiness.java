package demo.lowcode.platform.business;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import demo.lowcode.platform.entity.UserResourceRel;
import demo.lowcode.platform.mapper.UserResourceMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

@Service
public class UserResourceBusiness {
    private static final Set<String> TYPES = Set.of("SCENE", "DOMAIN", "DEVICE_MODEL", "TEMPLATE", "COMPONENT", "DEVICE");
    private final UserResourceMapper mapper;

    public UserResourceBusiness(UserResourceMapper mapper) {
        this.mapper = mapper;
    }

    public String normalizeUserId(String userId) {
        if (userId == null) return null;
        String normalized = userId.trim();
        if (normalized.isEmpty() || normalized.length() > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId 长度必须为 1 到 128 个字符");
        }
        return normalized;
    }

    public List<UserResourceRel> list(String userId) {
        String normalized = normalizeUserId(userId);
        if (normalized == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId 不能为空");
        return mapper.list(normalized);
    }

    public void bind(String userId, String resourceType, Long resourceId) {
        String normalized = normalizeUserId(userId);
        if (normalized == null) return;
        validateResource(resourceType, resourceId);
        mapper.bind(normalized, resourceType, resourceId);
    }

    public void bindExisting(UserResourceRel relation) {
        if (normalizeUserId(relation.getUserId()) == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId 不能为空");
        }
        validateResource(relation.getResourceType(), relation.getResourceId());
        if (!mapper.resourceExists(relation.getResourceType(), relation.getResourceId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资源不存在");
        }
        bind(relation.getUserId(), relation.getResourceType(), relation.getResourceId());
    }

    public void unbind(String userId, String resourceType, Long resourceId) {
        String normalized = normalizeUserId(userId);
        if (normalized == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId 不能为空");
        validateResource(resourceType, resourceId);
        mapper.unbind(normalized, resourceType, resourceId);
    }

    @Transactional
    public boolean delete(String resourceType, Long resourceId, Supplier<Boolean> action) {
        boolean deleted = action.get();
        if (deleted) mapper.deleteResource(resourceType, resourceId);
        return deleted;
    }

    public boolean visible(String userId, String resourceType, Long resourceId) {
        String normalized = normalizeUserId(userId);
        return normalized == null || mapper.related(normalized, resourceType, resourceId);
    }

    public <T> List<T> filter(List<T> resources, String userId, String resourceType, Function<T, Long> id) {
        String normalized = normalizeUserId(userId);
        if (normalized == null) return resources;
        Set<Long> ids = new HashSet<>(mapper.resourceIds(normalized, resourceType));
        return resources.stream().filter(resource -> ids.contains(id.apply(resource))).toList();
    }

    public <T> QueryWrapper<T> scope(QueryWrapper<T> query, String userId, String resourceType, String column) {
        String normalized = normalizeUserId(userId);
        if (normalized != null) {
            List<Long> ids = mapper.resourceIds(normalized, resourceType);
            if (ids.isEmpty()) query.apply("1 = 0");
            else query.in(column, ids);
        }
        return query;
    }

    @Transactional
    public <T> T create(String userId, String resourceType, Supplier<T> action, Function<T, Long> id) {
        normalizeUserId(userId);
        T resource = action.get();
        if (resource != null) bind(userId, resourceType, id.apply(resource));
        return resource;
    }

    private void validateResource(String resourceType, Long resourceId) {
        if (!TYPES.contains(resourceType == null ? "" : resourceType) || resourceId == null || resourceId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "无效的 resourceType 或 resourceId");
        }
    }
}
