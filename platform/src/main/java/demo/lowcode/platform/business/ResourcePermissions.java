package demo.lowcode.platform.business;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import demo.lowcode.platform.mapper.UserResourceMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
public class ResourcePermissions {
    private final JdbcTemplate db;
    private final UserResourceMapper links;
    private final ObjectMapper json;

    public ResourcePermissions(JdbcTemplate db, UserResourceMapper links, ObjectMapper json) {
        this.db = db;
        this.links = links;
        this.json = json;
    }

    public record Selection(Set<Long> domains, Set<Long> scenes, Set<Long> models, Boolean inherit, Set<String> devices) {}
    public record Change(Selection before, Selection selection) {}
    public record Scope(List<String> models, boolean inherit, Set<String> devices) {}

    private Set<String> explicitDevices(String id) {
        var rows = db.queryForList("SELECT device_ids FROM user_device_scope WHERE user_id=?",String.class,id);
        if (rows.isEmpty()) return null;
        try {
            return Set.of(json.readValue(rows.get(0),String[].class));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Invalid stored device selection",e);
        }
    }

    public Selection read(String id) {
        var devices = explicitDevices(id);
        return new Selection(Set.copyOf(links.resourceIds(id,"DOMAIN")), Set.copyOf(links.resourceIds(id,"SCENE")),
                Set.copyOf(links.resourceIds(id,"DEVICE_MODEL")), devices == null, devices == null ? Set.of() : devices);
    }

    public Scope scope(String id) {
        var models = db.queryForList("SELECT m.modelId FROM device_model m JOIN user_resource_rel r ON r.resource_id=m.id "
            + "WHERE r.user_id=? AND r.resource_type='DEVICE_MODEL'",String.class,id);
        var devices = explicitDevices(id);
        return new Scope(models,devices == null,devices == null ? Set.of() : devices);
    }

    private void update(String id,String type,Set<Long> previous,Set<Long> next) {
        for (Long key : next) {
            if (key == null || !links.resourceExists(type,key)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            if (!previous.contains(key)) links.bind(id,type,key);
        }
        for (Long key : previous) if (!next.contains(key)) links.unbind(id,type,key);
    }

    @Transactional
    public Selection save(String id, Change change, List<PermissionDirectory.Device> catalog) {
        Selection s = change.selection();
        if (s == null || s.models() == null || s.domains() == null || s.scenes() == null ||
                s.devices() == null || s.inherit() == null || (s.inherit() && !s.devices().isEmpty()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        db.queryForList("SELECT resource_type FROM user_resource_rel WHERE user_id=? FOR UPDATE",String.class,id);
        db.queryForList("SELECT user_id FROM user_device_scope WHERE user_id=? FOR UPDATE",String.class,id);
        var old = read(id);
        if (!old.equals(change.before())) throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (!s.inherit()) {
            var allowedModels = new HashSet<String>();
            db.query("SELECT id,modelId FROM device_model", (org.springframework.jdbc.core.RowCallbackHandler) row -> {
                if (s.models().contains(row.getLong(1))) allowedModels.add(row.getString(2));
            });
            Set<String> eligible = new HashSet<>();
            for (var device : catalog) if (allowedModels.contains(device.modelId())) eligible.add(device.id());
            if (!eligible.containsAll(s.devices())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        update(id,"DOMAIN",old.domains(),s.domains());
        update(id,"SCENE",old.scenes(),s.scenes());
        update(id,"DEVICE_MODEL",old.models(),s.models());
        if (s.inherit()) db.update("DELETE FROM user_device_scope WHERE user_id=?",id);
        else db.update("INSERT INTO user_device_scope(user_id,device_ids) VALUES (?,?) "
            + "ON DUPLICATE KEY UPDATE device_ids=VALUES(device_ids)",id,json.valueToTree(s.devices()).toString());
        return s;
    }
}
