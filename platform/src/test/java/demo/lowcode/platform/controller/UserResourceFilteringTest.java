package demo.lowcode.platform.controller;

import demo.lowcode.platform.business.*;
import demo.lowcode.platform.entity.*;
import demo.lowcode.platform.mapper.UserResourceMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UserResourceFilteringTest {
    private final UserResourceMapper mapper = mock(UserResourceMapper.class);
    private final UserResourceBusiness resources = new UserResourceBusiness(mapper);

    @Test
    void sceneEndpointsFilterBySuppliedUserAndPreserveUnscopedCalls() throws Exception {
        SceneBusiness business = mock(SceneBusiness.class);
        Scene first = scene(10L);
        Scene second = scene(20L);
        when(business.getAllScenes()).thenReturn(List.of(first, second));
        when(mapper.resourceIds("u1", "SCENE")).thenReturn(List.of(10L));
        when(mapper.resourceIds("u2", "SCENE")).thenReturn(List.of(20L));
        SceneController controller = new SceneController();
        controller.sceneBusiness = business;
        MockMvc mvc = mvc(controller);
        mvc.perform(get("/all-scenes").param("userId", "u1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sceneId").value(10));
        mvc.perform(get("/all-scenes").param("userId", "u2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].sceneId").value(20));
        mvc.perform(get("/all-scenes")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/scenes/20").param("userId", "u1")).andExpect(status().isNotFound());
        mvc.perform(get("/scenes/download/20").param("userId", "u1")).andExpect(status().isNotFound());
        verify(business, never()).downloadScene(anyLong(), anyString());
    }

    @Test
    void domainModelPaginationFiltersBeforeSlicingAndAliasAlsoFiltersDetails() throws Exception {
        DeviceModelBusiness business = mock(DeviceModelBusiness.class);
        DeviceModel first = model(1L);
        DeviceModel second = model(2L);
        DeviceModel third = model(3L);
        when(business.list(8L)).thenReturn(List.of(first, second, third));
        when(business.getByModelId("camera")).thenReturn(first);
        when(mapper.resourceIds("u1", "DEVICE_MODEL")).thenReturn(List.of(2L, 3L));
        DeviceModelController controller = new DeviceModelController();
        ReflectionTestUtils.setField(controller, "deviceModelBusiness", business);
        MockMvc mvc = mvc(controller);
        mvc.perform(get("/meta/device-models/page").param("domainId", "8").param("userId", "u1")
                        .param("current", "2").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(3));
        mvc.perform(get("/v1/device-types/camera").param("userId", "u1")).andExpect(status().isNotFound());
        mvc.perform(get("/meta/device-models/page").param("domainId", "8").param("userId", "u1")
                        .param("current", "2147483647").param("size", "2147483647"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void templateVisibilityUsesLocalPrimaryIdRatherThanExternalTemplateId() throws Exception {
        TemplateBusiness business = mock(TemplateBusiness.class);
        Template template = new Template();
        template.setId(5L);
        template.setTemplate_id(500L);
        when(business.getTemplateByTemplateId(500L)).thenReturn(template);
        when(mapper.related("u1", "TEMPLATE", 5L)).thenReturn(true);
        TemplateController controller = new TemplateController();
        ReflectionTestUtils.setField(controller, "templateBusiness", business);
        MockMvc mvc = mvc(controller);
        mvc.perform(get("/templates/500").param("userId", "u1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(5));
        mvc.perform(get("/templates/500").param("userId", "u2")).andExpect(status().isNotFound());
    }

    @Test
    void areaVisibilityFollowsSceneWithoutAddingAreaRelations() throws Exception {
        AreaBusiness business = mock(AreaBusiness.class);
        AreaController controller = new AreaController();
        ReflectionTestUtils.setField(controller, "areaBusiness", business);
        mvc(controller).perform(get("/areas").param("sceneId", "10").param("userId", "u1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        verifyNoInteractions(business);
    }

    private MockMvc mvc(Object controller) {
        ReflectionTestUtils.setField(controller, "userResources", resources);
        return MockMvcBuilders.standaloneSetup(controller).build();
    }

    private Scene scene(Long id) {
        Scene scene = new Scene();
        scene.setSceneId(id);
        return scene;
    }

    private DeviceModel model(Long id) {
        DeviceModel model = new DeviceModel();
        model.setId(id);
        return model;
    }
}
