package demo.lowcode.platform.controller;

import demo.lowcode.platform.dto.ComponentBindInfo;
import demo.lowcode.platform.dto.ComponentDto;
import demo.lowcode.platform.service.ComponentService;
import demo.lowcode.platform.business.UserResourceBusiness;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class ComponentController {

    private final ComponentService componentService;
    @Autowired
    private UserResourceBusiness userResources;

    @Autowired
    public ComponentController(ComponentService componentService) {
        this.componentService = componentService;
    }

    @GetMapping("/components")
    public ResponseEntity<?> getAllComponents(@RequestParam(required = false) Long domainId,
            @RequestParam(required = false) String userId) {
        try {
            List<ComponentDto> components;
            if (domainId!=null){
                components = componentService.getComponentListByDomain(domainId);
            }else{
                components = componentService.getAllComponents();
            }
            return new ResponseEntity<>(userResources.filter(components, userId, "COMPONENT", ComponentDto::getId), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>("Failed to fetch components: " + e.getMessage(),HttpStatus.CONFLICT);
        }
    }

    @GetMapping("/components/{id}")
    public ResponseEntity<?> getComponentById(@PathVariable Long id, @RequestParam(required = false) String userId) {
        if (!userResources.visible(userId, "COMPONENT", id)) return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        try {
            ComponentDto component = componentService.getComponentById(id);
            if (component == null) {
                throw new RuntimeException("Component not found");
            }
            return new ResponseEntity<>(component, HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>("Failed to fetch components: " + e.getMessage(),HttpStatus.CONFLICT);
        }
    }

    @PostMapping("/components")
    public ResponseEntity<?> createComponent(@RequestBody ComponentDto componentDto, @RequestParam(required = false) String userId) {
        try {
            ComponentDto createdComponent = userResources.create(userId, "COMPONENT", () -> componentService.createComponent(componentDto), ComponentDto::getId);
            return new ResponseEntity<>(createdComponent, HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>("Failed to create component: " + e.getMessage(),HttpStatus.CONFLICT);
        }
    }

    @PutMapping("/components/{id}")
    public ResponseEntity<?> updateComponent(@PathVariable Long id, @RequestBody ComponentDto componentDto) {
        try {
            ComponentDto updatedComponent = componentService.updateComponent(id, componentDto);
            if (updatedComponent == null) {
                throw new RuntimeException("Component not found");
            }
            return new ResponseEntity<>(updatedComponent, HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>("Failed to update component: " + e.getMessage(),HttpStatus.CONFLICT);
        }
    }

    @DeleteMapping("/components/{id}")
    public ResponseEntity<?> deleteComponent(@PathVariable Long id) {
        try {
            boolean success = userResources.delete("COMPONENT", id, () -> componentService.deleteComponent(id));
            if (!success) {
                throw new RuntimeException("Component not found or could not be deleted");
            }
            return new ResponseEntity<>(true, HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>("Failed to delete component: " + e.getMessage(),HttpStatus.CONFLICT);
        }
    }

    @PostMapping("/domain/component/binding")
    @ApiOperation(value = "领域绑定组件")
    public ResponseEntity<?> bindComponent(@RequestBody ComponentBindInfo bindInfo){
        try {
            componentService.bindDomainAndComponent(bindInfo.getDomainId(), bindInfo.getComponentId());
            return new ResponseEntity<>("绑定成功",HttpStatus.OK);
        }catch (RuntimeException e){
            return new ResponseEntity<>(e.getMessage(),HttpStatus.CONFLICT);
        }
    }

    @PostMapping("/domain/component/unbinding")
    @ApiOperation(value = "领域取消绑定组件")
    public ResponseEntity<?> unbindComponent(@RequestBody ComponentBindInfo bindInfo){
        try {
            componentService.unbindDomainAndComponent(bindInfo.getDomainId(), bindInfo.getComponentId());
            return new ResponseEntity<>("取消绑定成功",HttpStatus.OK);
        }catch (RuntimeException e){
            return new ResponseEntity<>(e.getMessage(),HttpStatus.CONFLICT);
        }
    }
}
