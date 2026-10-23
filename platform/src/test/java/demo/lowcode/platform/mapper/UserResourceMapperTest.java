package demo.lowcode.platform.mapper;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class UserResourceMapperTest {
    @Test
    void loadsXmlAndBindsUserValuesWithoutPuttingThemIntoSql() throws Exception {
        MybatisConfiguration configuration = new MybatisConfiguration();
        String resource = "mapper/UserResourceMapper.xml";
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(input);
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        String namespace = UserResourceMapper.class.getName() + ".";
        Map<String, Object> parameters = Map.of("userId", "user' OR 1=1 --", "resourceType", "SCENE", "resourceId", 10L);
        BoundSql binding = configuration.getMappedStatement(namespace + "bind").getBoundSql(parameters);
        assertFalse(binding.getSql().contains("OR 1=1"));
        assertEquals(3, binding.getParameterMappings().size());
        assertTrue(binding.getSql().contains("ON DUPLICATE KEY"));
        Map<String, String> tables = Map.of("SCENE", "scene", "DOMAIN", "domain", "DEVICE_MODEL", "device_model",
                "TEMPLATE", "template", "COMPONENT", "component", "DEVICE", "device");
        for (Map.Entry<String, String> entry : tables.entrySet()) {
            BoundSql sql = configuration.getMappedStatement(namespace + "resourceExists")
                    .getBoundSql(Map.of("resourceType", entry.getKey(), "resourceId", 10L));
            assertTrue(sql.getSql().contains("FROM " + entry.getValue() + " WHERE"));
            assertEquals(1, sql.getParameterMappings().size());
        }
    }
}
