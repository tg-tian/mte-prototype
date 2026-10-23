package demo.lowcode.platform.mapper;

import demo.lowcode.platform.entity.UserResourceRel;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface UserResourceMapper {
    @Select("SELECT user_id, resource_type, resource_id FROM user_resource_rel "
            + "WHERE user_id = #{userId} ORDER BY resource_type, resource_id")
    List<UserResourceRel> list(String userId);

    @Select("SELECT resource_id FROM user_resource_rel "
            + "WHERE user_id = #{userId} AND resource_type = #{resourceType}")
    List<Long> resourceIds(@Param("userId") String userId, @Param("resourceType") String resourceType);

    @Select("SELECT EXISTS (SELECT 1 FROM user_resource_rel WHERE user_id = #{userId} "
            + "AND resource_type = #{resourceType} AND resource_id = #{resourceId})")
    boolean related(@Param("userId") String userId, @Param("resourceType") String resourceType,
                    @Param("resourceId") Long resourceId);

    @Insert("INSERT INTO user_resource_rel (user_id, resource_type, resource_id) "
            + "VALUES (#{userId}, #{resourceType}, #{resourceId}) "
            + "ON DUPLICATE KEY UPDATE resource_id = VALUES(resource_id)")
    int bind(@Param("userId") String userId, @Param("resourceType") String resourceType,
             @Param("resourceId") Long resourceId);

    @Delete("DELETE FROM user_resource_rel WHERE user_id = #{userId} "
            + "AND resource_type = #{resourceType} AND resource_id = #{resourceId}")
    int unbind(@Param("userId") String userId, @Param("resourceType") String resourceType,
               @Param("resourceId") Long resourceId);

    @Delete("DELETE FROM user_resource_rel WHERE resource_type = #{resourceType} AND resource_id = #{resourceId}")
    int deleteResource(@Param("resourceType") String resourceType, @Param("resourceId") Long resourceId);

    boolean resourceExists(@Param("resourceType") String resourceType, @Param("resourceId") Long resourceId);
}
