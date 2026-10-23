package demo.lowcode.platform.controller;

import demo.lowcode.platform.business.AreaBusiness;
import demo.lowcode.platform.business.UserResourceBusiness;
import demo.lowcode.platform.dto.NewArea;
import demo.lowcode.platform.entity.Area;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import jakarta.annotation.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@CrossOrigin
@Api(value = "区域接口", tags = {"区域实例管理"})
public class AreaController {
    @Resource
    private AreaBusiness areaBusiness;
    @Resource
    private UserResourceBusiness userResources;


    @GetMapping("/areas")
    @ApiOperation(value = "获取当前场景的区域列表")
    public ResponseEntity<?> getAreas(@RequestParam Long sceneId, @RequestParam(required = false) String userId) {
        if (!userResources.visible(userId, "SCENE", sceneId)) return new ResponseEntity<>(List.of(), HttpStatus.OK);
        try {
            List<Area> areaList = areaBusiness.getAreaListByScene(sceneId);
            return new ResponseEntity<>(areaList, HttpStatus.OK);
        } catch (RuntimeException e) {
            System.err.println("区域读取失败: " + e.getMessage());
            return new ResponseEntity<>("未查询到区域列表", HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping("/areas")
    @ApiOperation(value = "创建新的区域")
    public ResponseEntity<?> createArea(@RequestBody NewArea newArea) {
        try {
            Area area = areaBusiness.createArea(newArea);
            return new ResponseEntity<>(area, HttpStatus.CREATED);
        } catch (RuntimeException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.CONFLICT);
        }
    }

    @PutMapping("/areas/{id}")
    @ApiOperation(value = "更新区域信息")
    public ResponseEntity<?> updateArea(@PathVariable("id") Long id, @RequestBody NewArea updatedArea) {
        try {
            Area area = areaBusiness.updateArea(id, updatedArea);
            return new ResponseEntity<>(area, HttpStatus.OK);
        } catch (RuntimeException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.CONFLICT);
        }
    }

    @DeleteMapping("/areas/{id}")
    @ApiOperation(value = "删除区域")
    public ResponseEntity<?> deleteArea(@PathVariable("id") Long id) {
        try {
            areaBusiness.deleteAreaById(id);
            return new ResponseEntity<>("删除成功", HttpStatus.OK);
        } catch (RuntimeException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.CONFLICT);
        }
    }

    @PutMapping("/areas/addChildren")
    @ApiOperation(value = "更新区域信息")
    public ResponseEntity<?> addChildren(@RequestParam Long parentId, @RequestBody List<Long> childrenIds) {
        try {
            areaBusiness.addChildren(parentId,childrenIds);
            return new ResponseEntity<>("新增子结点成功",HttpStatus.OK);
        } catch (RuntimeException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.CONFLICT);
        }
    }

    @GetMapping("/areas/buildAreaTree/{id}")
    @ApiOperation(value = "构建区域树")
    public ResponseEntity<?> buildAreaTree(@PathVariable("id") Long sceneId, @RequestParam Long areaId,
            @RequestParam(required = false) String userId) {
        if (!userResources.visible(userId, "SCENE", sceneId)) return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        try {
            NewArea area = areaBusiness.buildAreaTree(sceneId,areaId);
            return new ResponseEntity<>(area,HttpStatus.OK);
        } catch (RuntimeException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.CONFLICT);
        }
    }

    @PutMapping("/areas/deleteParent/{id}")
    @ApiOperation(value = "删除区域父区域")
    public ResponseEntity<?> deleteParent(@PathVariable("id") Long id) {
        try {
            areaBusiness.deleteParent(id);
            return new ResponseEntity<>("删除成功",HttpStatus.OK);
        } catch (RuntimeException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.CONFLICT);
        }
    }

}
