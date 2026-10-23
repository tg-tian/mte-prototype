package demo.lowcode.platform.business;

import demo.lowcode.platform.dto.ComponentDto;
import demo.lowcode.platform.dto.DomainTemInfo;
import demo.lowcode.platform.dto.Location;
import demo.lowcode.platform.dto.NewArea;
import demo.lowcode.platform.dto.NewDomain;
import demo.lowcode.platform.dto.NewScene;
import demo.lowcode.platform.dto.SceneTemInfo;
import demo.lowcode.platform.entity.Area;
import demo.lowcode.platform.entity.Component;
import demo.lowcode.platform.entity.DeviceModel;
import demo.lowcode.platform.entity.Domain;
import demo.lowcode.platform.entity.Scene;
import demo.lowcode.platform.mapper.AreaMapper;
import demo.lowcode.platform.mapper.ComponentMapper;
import demo.lowcode.platform.mapper.DeviceModelMapper;
import demo.lowcode.platform.mapper.DomainComponentMapper;
import demo.lowcode.platform.mapper.DomainDeviceModelMapper;
import demo.lowcode.platform.mapper.DomainMapper;
import demo.lowcode.platform.mapper.DomainTemplateMapper;
import demo.lowcode.platform.mapper.SceneMapper;
import demo.lowcode.platform.mapper.StoredFileMapper;
import demo.lowcode.platform.mapper.TemplateMapper;
import demo.lowcode.platform.service.FileService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SceneBusinessImportTest {

    @Test
    void importingTheSameSceneForTwoUsersAddsRelationsWithoutCreatingAnotherScene() {
        ImportContext ctx = existingSceneContext();
        SceneTemInfo info = sceneInfo(sceneData(100L, "code", 7L), List.of());
        info.setUserId("user1");
        ctx.business.importScene(info);
        ctx.business.importScene(info, "user2");
        verify(ctx.userResources).bind("user1", "SCENE", 100L);
        verify(ctx.userResources).bind("user2", "SCENE", 100L);
        verify(ctx.sceneMapper, never()).insert(any(Scene.class));
    }

    @Test
    void packageUsesManifestUserAndExplicitImportUserOverridesIt() throws Exception {
        ImportContext ctx = existingSceneContext();
        byte[] sceneJson = new ObjectMapper().writeValueAsBytes(sceneInfo(sceneData(100L, "code", 7L), List.of()));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write("{\"version\":1,\"userId\":\"user1\"}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("scene.json"));
            zip.write(sceneJson);
            zip.closeEntry();
        }
        MockMultipartFile file = new MockMultipartFile("file", "scene.zip", "application/zip", output.toByteArray());
        ctx.business.importScene(file);
        ctx.business.importScene(file, "user2");
        verify(ctx.userResources).bind("user1", "SCENE", 100L);
        verify(ctx.userResources).bind("user2", "SCENE", 100L);
    }

    @Test
    void exportCarriesUserIdInBothManifestAndSceneJson() throws Exception {
        ImportContext ctx = new ImportContext();
        when(ctx.sceneMapper.selectBySceneIdValue(100L)).thenReturn(scene(100L, "code"));
        byte[] exported = ctx.business.downloadScene(100L, "user1");
        int checked = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(exported))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.getName().equals("manifest.json") || entry.getName().equals("scene.json")) {
                    assertEquals("user1", new ObjectMapper().readTree(zip.readAllBytes()).path("userId").asText());
                    checked++;
                }
            }
        }
        assertEquals(2, checked);
    }

    private static ImportContext existingSceneContext() {
        ImportContext ctx = new ImportContext();
        Domain domain = domain(7L, "domain-code");
        Scene scene = scene(100L, "code");
        when(ctx.domainMapper.selectById(7L)).thenReturn(domain);
        when(ctx.sceneMapper.selectBySceneIdValue(100L)).thenReturn(scene);
        when(ctx.sceneMapper.selectBySceneCode("code")).thenReturn(scene);
        return ctx;
    }

    @Test
    void importSceneUpdatesExistingSceneAndAreaByLogicId() {
        ImportContext ctx = new ImportContext();
        Domain domain = domain(7L, "domain-code");
        Scene existingScene = scene(100L, "old-code");
        Area existingArea = area(200L);
        when(ctx.domainMapper.selectById(7L)).thenReturn(domain);
        when(ctx.sceneMapper.selectBySceneIdValue(100L)).thenReturn(existingScene);
        when(ctx.sceneMapper.selectBySceneCode("updated-code")).thenReturn(existingScene);
        when(ctx.areaMapper.selectByAreaIdValue(200L)).thenReturn(existingArea);

        Scene result = ctx.business.importScene(sceneInfo(sceneData(100L, " updated-code ", 7L), List.of(areaData(200L))));

        assertSame(existingScene, result);
        verify(ctx.sceneMapper, never()).insert(any(Scene.class));
        verify(ctx.areaMapper, never()).insert(any(Area.class));

        ArgumentCaptor<Scene> sceneCaptor = ArgumentCaptor.forClass(Scene.class);
        verify(ctx.sceneMapper).updateBySceneIdValue(ctx.sceneIdCaptor.capture(), sceneCaptor.capture());
        assertEquals(100L, ctx.sceneIdCaptor.getValue());
        assertEquals("updated-code", sceneCaptor.getValue().getSceneCode());
        assertEquals("updated scene", sceneCaptor.getValue().getSceneName());
        assertEquals(7L, sceneCaptor.getValue().getDomainId());
        assertEquals(121.5f, sceneCaptor.getValue().getLongitude());

        ArgumentCaptor<Area> areaCaptor = ArgumentCaptor.forClass(Area.class);
        verify(ctx.areaMapper).updateByAreaIdValue(ctx.areaIdCaptor.capture(), areaCaptor.capture());
        assertEquals(200L, ctx.areaIdCaptor.getValue());
        assertEquals("updated area", areaCaptor.getValue().getName());
        assertEquals(100L, areaCaptor.getValue().getSceneId());
    }

    @Test
    void importDomainResourcesDoesNotMatchByPhysicalPrimaryId() {
        ImportContext ctx = new ImportContext();
        Domain domain = domain(7L, "domain-code");
        when(ctx.domainMapper.getDomainByCode("domain-code")).thenReturn(domain);
        when(ctx.domainMapper.selectById(7L)).thenReturn(domain);

        SceneTemInfo info = sceneInfo(sceneData(101L, "new-scene", 7L), List.of());
        DomainTemInfo domainInfo = new DomainTemInfo();
        NewDomain domainData = new NewDomain();
        domainData.setCode("domain-code");
        domainInfo.setDomainData(domainData);
        ComponentDto component = new ComponentDto();
        component.setId(123L);
        component.setCode("new-component");
        DeviceModel deviceModel = new DeviceModel();
        deviceModel.setId(456L);
        deviceModel.setModelId("new-model");
        domainInfo.setComponents(List.of(component));
        domainInfo.setDeviceTypes(List.of(deviceModel));
        info.setDomainInfo(domainInfo);

        ctx.business.importScene(info);

        verify(ctx.componentMapper, never()).selectById(123L);
        verify(ctx.deviceModelMapper, never()).selectById(456L);
        verify(ctx.componentMapper).insert(any(Component.class));
        verify(ctx.deviceModelMapper).insert(any(DeviceModel.class));
    }

    private static SceneTemInfo sceneInfo(NewScene sceneData, List<NewArea> areaTree) {
        SceneTemInfo info = new SceneTemInfo();
        info.setSceneData(sceneData);
        info.setAreaTree(areaTree);
        return info;
    }

    private static NewScene sceneData(Long sceneId, String code, Long domainId) {
        NewScene scene = new NewScene();
        scene.setSceneId(sceneId);
        scene.setCode(code);
        scene.setName("updated scene");
        scene.setDomainId(domainId);
        scene.setStatus("1");
        scene.setDescription("updated description");
        scene.setImageUrl("/file/image/1");
        scene.setPolygon("[]");
        Location location = new Location();
        location.setLng(121.5f);
        location.setLat(31.2f);
        scene.setLocation(location);
        return scene;
    }

    private static NewArea areaData(Long areaId) {
        NewArea area = new NewArea();
        area.setId(areaId);
        area.setName("updated area");
        area.setDescription("updated area description");
        area.setPolygon("[]");
        return area;
    }

    private static Scene scene(Long sceneId, String code) {
        Scene scene = new Scene();
        scene.setId(1L);
        scene.setSceneId(sceneId);
        scene.setSceneCode(code);
        return scene;
    }

    private static Area area(Long areaId) {
        Area area = new Area();
        area.setPk(1L);
        area.setId(areaId);
        return area;
    }

    private static Domain domain(Long domainId, String code) {
        Domain domain = new Domain();
        domain.setDomainId(domainId);
        domain.setDomainCode(code);
        return domain;
    }

    private static final class ImportContext {
        final SceneMapper sceneMapper = mock(SceneMapper.class);
        final DomainMapper domainMapper = mock(DomainMapper.class);
        final DomainBusiness domainBusiness = mock(DomainBusiness.class);
        final AreaBusiness areaBusiness = mock(AreaBusiness.class);
        final AreaMapper areaMapper = mock(AreaMapper.class);
        final TemplateMapper templateMapper = mock(TemplateMapper.class);
        final DomainTemplateMapper domainTemplateMapper = mock(DomainTemplateMapper.class);
        final ComponentMapper componentMapper = mock(ComponentMapper.class);
        final DomainComponentMapper domainComponentMapper = mock(DomainComponentMapper.class);
        final DeviceModelMapper deviceModelMapper = mock(DeviceModelMapper.class);
        final DomainDeviceModelMapper domainDeviceModelMapper = mock(DomainDeviceModelMapper.class);
        final StoredFileMapper storedFileMapper = mock(StoredFileMapper.class);
        final FileService fileService = mock(FileService.class);
        final UserResourceBusiness userResources = mock(UserResourceBusiness.class);
        final ArgumentCaptor<Long> sceneIdCaptor = ArgumentCaptor.forClass(Long.class);
        final ArgumentCaptor<Long> areaIdCaptor = ArgumentCaptor.forClass(Long.class);
        final SceneBusiness business = new SceneBusiness(
                sceneMapper,
                domainMapper,
                domainBusiness,
                areaBusiness,
                areaMapper,
                templateMapper,
                domainTemplateMapper,
                componentMapper,
                domainComponentMapper,
                deviceModelMapper,
                domainDeviceModelMapper,
                storedFileMapper,
                fileService
        );

        ImportContext() {
            ReflectionTestUtils.setField(business, "userResources", userResources);
            when(userResources.normalizeUserId(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        }
    }
}
