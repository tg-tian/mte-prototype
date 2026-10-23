package demo.lowcode.platform.business;

import demo.lowcode.platform.dto.*;
import demo.lowcode.platform.entity.*;
import demo.lowcode.platform.mapper.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DomainUserResourceTest {
    private final DomainMapper domainMapper = mock(DomainMapper.class);
    private final TemplateMapper templateMapper = mock(TemplateMapper.class);
    private final ComponentMapper componentMapper = mock(ComponentMapper.class);
    private final DeviceModelMapper deviceModelMapper = mock(DeviceModelMapper.class);
    private final UserResourceMapper relations = mock(UserResourceMapper.class);
    private final DomainBusiness business = new DomainBusiness(domainMapper, templateMapper,
            mock(DomainTemplateMapper.class), mock(DomainComponentMapper.class), componentMapper,
            deviceModelMapper, mock(DomainDeviceModelMapper.class));

    DomainUserResourceTest() {
        ReflectionTestUtils.setField(business, "userResources", new UserResourceBusiness(relations));
    }

    @Test
    void importingAssociatesOnlyResourcesActuallyIncludedInTheDomainPayload() {
        Domain domain = new Domain();
        domain.setDomainId(7L);
        DomainTemInfo info = new DomainTemInfo();
        DeviceModel model = new DeviceModel();
        model.setId(90L);
        model.setModelId("camera");
        DeviceModel localModel = new DeviceModel();
        localModel.setId(12L);
        when(deviceModelMapper.selectByModelId("camera")).thenReturn(localModel);
        info.setDeviceTypes(List.of(model));
        business.bindUserResources("u1", domain, info);
        verify(relations).bind("u1", "DOMAIN", 7L);
        verify(relations).bind("u1", "DEVICE_MODEL", 12L);
        verifyNoMoreInteractions(relations);
    }

    @Test
    void exportFiltersDomainDependenciesSeparatelyForTheUser() {
        DomainTemInfo info = new DomainTemInfo();
        DeviceModel allowed = new DeviceModel();
        allowed.setId(12L);
        DeviceModel hidden = new DeviceModel();
        hidden.setId(13L);
        info.setDeviceTypes(List.of(allowed, hidden));
        info.setComponents(List.of(new ComponentDto()));
        when(relations.resourceIds("u1", "DEVICE_MODEL")).thenReturn(List.of(12L));
        DomainTemInfo result = business.filterExportInfo(info, "u1");
        assertEquals("u1", result.getUserId());
        assertEquals(List.of(allowed), result.getDeviceTypes());
        assertTrue(result.getComponents().isEmpty());
    }
}
