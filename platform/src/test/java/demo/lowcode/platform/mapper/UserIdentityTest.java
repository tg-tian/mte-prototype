package demo.lowcode.platform.mapper;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import demo.lowcode.platform.entity.User;
import demo.lowcode.platform.util.TokenUtils;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.ResultMapping;
import org.junit.jupiter.api.Test;

import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.*;

class UserIdentityTest {
    @Test
    void existingTokenUtilityAcceptsStringUserIds() {
        User user = new User();
        user.setUser_id("admin");
        user.setUser_name("admin");
        user.setRole_id("1");
        assertEquals("admin", TokenUtils.checkToken(TokenUtils.createToken(user)).get("id"));
    }

    @Test
    void loginMapsUnderscoreColumnsToStringIdentityFields() throws Exception {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        String resource = "mapper/UserMapper.xml";
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(input);
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        var resultMap = configuration.getMappedStatement(UserMapper.class.getName() + ".login").getResultMaps().get(0);
        for (String field : new String[]{"user_id", "role_id"}) {
            ResultMapping mapping = resultMap.getResultMappings().stream()
                    .filter(value -> field.equals(value.getColumn())).findFirst().orElseThrow();
            assertEquals(field, mapping.getProperty());
            assertEquals(String.class, mapping.getJavaType());
        }
    }
}
