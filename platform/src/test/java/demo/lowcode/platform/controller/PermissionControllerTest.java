package demo.lowcode.platform.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import demo.lowcode.platform.business.*;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PermissionControllerTest {
    @Test void catalogUsesHttpWithoutWebsocketUpgrade() throws Exception {
        var devices = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        devices.createContext("/internal/permission-devices", exchange -> {
            var headers = exchange.getRequestHeaders();
            if (headers.containsKey("Upgrade") || !"test-key".equals(headers.getFirst("X-Device-Service"))) {
                exchange.sendResponseHeaders(400,-1);
            } else {
                var body = "[{\"id\":\"ac001\",\"name\":\"AC\",\"modelId\":\"ac\"}]".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200,body.length);
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });
        devices.start();
        try {
            var directory = new PermissionDirectory(new ObjectMapper(),"",
                    "http://127.0.0.1:" + devices.getAddress().getPort(),"test-key");
            assertEquals("ac001", directory.devices().get(0).id());
        } finally { devices.stop(0); }
    }

    @Test void adminIsVerifiedFromSessionForLegacyAndNewRoutes() throws Exception {
        var runtime = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        runtime.createContext("/api/runtime/sys/v1.0/userinfos/data", exchange -> {
            String id = "caf_web_session=verified".equals(exchange.getRequestHeaders().getFirst("Cookie")) ? "admin" : "other";
            byte[] data = ("{\"userInfo\":{\"userId\":\"" + id + "\"}}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200,data.length);
            exchange.getResponseBody().write(data);
            exchange.close();
        });
        runtime.start();
        try {
            var business = mock(UserResourceBusiness.class);
            var directory = new PermissionDirectory(new ObjectMapper(),"http://127.0.0.1:" + runtime.getAddress().getPort(),"","");
            var mvc = MockMvcBuilders.standaloneSetup(new UserResourceController(business,directory,mock(ResourcePermissions.class))).build();
            mvc.perform(get("/user-resources/users?userId=admin")).andExpect(status().isUnauthorized());
            var other = new Cookie("caf_web_session","other");
            mvc.perform(post("/user-resources?userId=admin").cookie(other).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
            mvc.perform(put("/user-resources/permissions?userId=admin").cookie(other).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
            var admin = new Cookie("caf_web_session","verified");
            mvc.perform(delete("/user-resources?userId=x&resourceType=SCENE&resourceId=28").cookie(admin)
                .header("Origin","https://other.invalid")).andExpect(status().isForbidden());
            verifyNoInteractions(business);
            mvc.perform(get("/user-resources?userId=test").cookie(admin)).andExpect(status().isOk());
            verify(business).list("test");
        } finally { runtime.stop(0); }
    }
}
