package demo.lowcode.platform.business;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import demo.lowcode.platform.entity.UserResourceRel;
import demo.lowcode.platform.mapper.UserResourceMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserResourceBusinessTest {
    private final UserResourceMapper mapper = mock(UserResourceMapper.class);
    private final UserResourceBusiness business = new UserResourceBusiness(mapper);

    @Test
    void filtersTwoUsersAndAllowsSharedResources() {
        when(mapper.resourceIds("user1", "SCENE")).thenReturn(List.of(1L, 3L));
        when(mapper.resourceIds("user2", "SCENE")).thenReturn(List.of(2L, 3L));
        List<Long> scenes = List.of(1L, 2L, 3L);
        assertEquals(List.of(1L, 3L), business.filter(scenes, "user1", "SCENE", id -> id));
        assertEquals(List.of(2L, 3L), business.filter(scenes, "user2", "SCENE", id -> id));
        assertTrue(business.filter(scenes, "unknown", "SCENE", id -> id).isEmpty());
    }

    @Test
    void missingUserIdPreservesExistingCallsWithoutQueryingRelations() {
        List<Long> scenes = List.of(1L, 2L);
        assertSame(scenes, business.filter(scenes, null, "SCENE", id -> id));
        assertTrue(business.visible(null, "SCENE", 1L));
        QueryWrapper<Object> query = new QueryWrapper<>();
        assertSame(query, business.scope(query, null, "SCENE", "scene_id"));
        verifyNoInteractions(mapper);
    }

    @Test
    void emptyRelationsProduceAnEmptySqlScopeRatherThanAnUnfilteredPage() {
        QueryWrapper<Object> query = business.scope(new QueryWrapper<>(), "unknown", "DEVICE_MODEL", "id");
        assertTrue(query.getSqlSegment().contains("1 = 0"));
    }

    @Test
    void pageScopeContainsOnlyRelatedIds() {
        when(mapper.resourceIds("user1", "DEVICE_MODEL")).thenReturn(List.of(10L, 20L));
        QueryWrapper<Object> query = business.scope(new QueryWrapper<>(), "user1", "DEVICE_MODEL", "id");
        assertTrue(query.getSqlSegment().contains("id IN"));
        assertTrue(query.getParamNameValuePairs().containsValue(10L));
        assertTrue(query.getParamNameValuePairs().containsValue(20L));
    }

    @Test
    void invalidUserIdIsRejectedBeforeCreatingData() {
        AtomicBoolean created = new AtomicBoolean();
        assertThrows(ResponseStatusException.class, () -> business.create(" ", "SCENE", () -> {
            created.set(true);
            return 1L;
        }, id -> id));
        assertFalse(created.get());
        verifyNoInteractions(mapper);
    }

    @Test
    void bindingRequiresAValidTypeAndExistingResourceButDoesNotRequireAnAccount() {
        UserResourceRel relation = new UserResourceRel();
        relation.setUserId("external-user");
        relation.setResourceType("SCENE");
        relation.setResourceId(10L);
        assertThrows(ResponseStatusException.class, () -> business.bindExisting(relation));
        verify(mapper, never()).bind(anyString(), anyString(), anyLong());
        when(mapper.resourceExists("SCENE", 10L)).thenReturn(true);
        business.bindExisting(relation);
        verify(mapper).bind("external-user", "SCENE", 10L);
        relation.setResourceType("scene; DROP TABLE scene");
        assertThrows(ResponseStatusException.class, () -> business.bindExisting(relation));
    }

    @Test
    void unbindingDoesNotDeleteTheSharedResourceAndFailedDeletionKeepsRelations() {
        business.unbind("user1", "SCENE", 10L);
        verify(mapper).unbind("user1", "SCENE", 10L);
        verify(mapper, never()).deleteResource(anyString(), anyLong());
        assertFalse(business.delete("SCENE", 10L, () -> false));
        verify(mapper, never()).deleteResource(anyString(), anyLong());
        assertTrue(business.delete("SCENE", 10L, () -> true));
        verify(mapper).deleteResource("SCENE", 10L);
    }
}
