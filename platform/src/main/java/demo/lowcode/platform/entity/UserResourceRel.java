package demo.lowcode.platform.entity;

import lombok.Data;

@Data
public class UserResourceRel {
    private String userId;
    private String resourceType;
    private Long resourceId;
}
