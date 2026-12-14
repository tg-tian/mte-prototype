package demo.lowcode.platform.business;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

@Service
public class PermissionDirectory {
    // The device service shares its HTTP port with WebSocket. Do not send an h2c upgrade.
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(3)).build();
    private final ObjectMapper json;
    private final String runtime, devices, serviceKey;

    public PermissionDirectory(ObjectMapper json, @Value("${permissions.runtime-url:http://127.0.0.1:5200}") String runtime,
            @Value("${permissions.device-url:http://127.0.0.1:3000}") String devices,
            @Value("${permissions.service-key:}") String serviceKey) {
        this.json = json;
        this.runtime = runtime + "/api/runtime/sys/v1.0/";
        this.devices = devices;
        this.serviceKey = serviceKey;
    }

    private JsonNode send(HttpRequest.Builder request) {
        try {
            var response = http.send(request.timeout(Duration.ofSeconds(8)).build(), HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                if (response.statusCode() == 401 || response.statusCode() == 403 || response.statusCode() == 302)
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN);
                if (response.statusCode() == 404) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
                if (response.statusCode() != 200) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
                return json.readTree(body);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        } catch (java.io.IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        }
    }

    private HttpRequest.Builder runtime(String path, String session) {
        return HttpRequest.newBuilder(URI.create(runtime + path)).header("Cookie", "caf_web_session=" + session);
    }

    public void requireAdmin(String session) {
        if (session == null || session.isBlank() || session.contains(";"))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var identity = send(runtime("userinfos/data", session));
        if (!"admin".equals(identity.path("userInfo").path("userId").asText()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    public record User(String id, String code, String name) {}
    private User user(JsonNode row) {
        return new User(row.path("id").asText(""),row.path("code").asText(""),row.path("name").asText(""));
    }

    public List<User> users(String session, String keyword) {
        if (keyword.length() > 128) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var filter = json.createObjectNode().put("pageIndex",1).put("pageSize",50).put("queryMode","0003")
            .put("codeOrName",keyword.trim()).put("withAllOrg",true).put("withAllGroup",true);
        var rows = send(runtime("users/queryUsers",session).header("Content-Type","application/json")
            .POST(HttpRequest.BodyPublishers.ofString(filter.toString()))).path("data");
        if (!rows.isArray()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        var result = new LinkedHashMap<String,User>();
        for (var row : rows) {
            var u = user(row);
            if (!u.id().isBlank()) result.put(u.id(),u);
        }
        if ("admin".contains(keyword.trim().toLowerCase(Locale.ROOT)) || "系统管理员".contains(keyword.trim()))
            result.putIfAbsent("admin", new User("admin","admin","系统管理员"));
        return List.copyOf(result.values());
    }

    public void requireUser(String session, String id) {
        if ("admin".equals(id)) return;
        if (id == null || !id.matches("[a-zA-Z0-9_@-][a-zA-Z0-9_.@-]{0,127}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var rows = send(runtime("users/" + id,session));
        var row = rows.isArray() ? rows.path(0) : rows;
        if (!id.equals(user(row).id())) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    public record Device(String id, String name, String modelId) {}
    public List<Device> devices() {
        if (serviceKey.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        var rows = send(HttpRequest.newBuilder(URI.create(devices + "/internal/permission-devices"))
            .header("X-Device-Service",serviceKey));
        if (!rows.isArray()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        return Arrays.asList(json.convertValue(rows, Device[].class));
    }
}
