package demo.lowcode.platform.business;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import demo.lowcode.platform.common.CommonConfig;
import demo.lowcode.platform.dto.*;
import demo.lowcode.platform.entity.*;
import demo.lowcode.platform.mapper.*;
import demo.lowcode.platform.model.*;
import demo.lowcode.platform.service.FileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

@Service
public class SceneBusiness {
    @Autowired
    private UserResourceBusiness userResources;

    private static final Pattern IMAGE_FILE_URL_PATTERN = Pattern.compile("^/file/image/(\\d+)$");
    private static final String PACKAGE_MANIFEST_FILE = "manifest.json";
    private static final String PACKAGE_SCENE_FILE = "scene.json";
    private static final String PACKAGE_TEMPLATES_FILE = "templates.json";
    private static final String PACKAGE_FILES_FILE = "files.json";
    private static final String PACKAGE_BLOBS_DIR = "blobs/";

    private final SceneMapper sceneMapper;
    private final DomainMapper domainMapper;
    private final DomainBusiness domainBusiness;
    private final AreaBusiness areaBusiness;
    private final AreaMapper areaMapper;
    private final TemplateMapper templateMapper;
    private final DomainTemplateMapper domainTemplateMapper;
    private final ComponentMapper componentMapper;
    private final DomainComponentMapper domainComponentMapper;
    private final DeviceModelMapper deviceModelMapper;
    private final DomainDeviceModelMapper domainDeviceModelMapper;
    private final StoredFileMapper storedFileMapper;
    private final FileService fileService;

    @Autowired
    public SceneBusiness(
            SceneMapper sceneMapper,
            DomainMapper domainMapper,
            DomainBusiness domainBusiness,
            AreaBusiness areaBusiness,
            AreaMapper areaMapper,
            TemplateMapper templateMapper,
            DomainTemplateMapper domainTemplateMapper,
            ComponentMapper componentMapper,
            DomainComponentMapper domainComponentMapper,
            DeviceModelMapper deviceModelMapper,
            DomainDeviceModelMapper domainDeviceModelMapper,
            StoredFileMapper storedFileMapper,
            FileService fileService
    ) {
        this.sceneMapper = sceneMapper;
        this.domainMapper = domainMapper;
        this.domainBusiness = domainBusiness;
        this.areaBusiness = areaBusiness;
        this.areaMapper = areaMapper;
        this.templateMapper = templateMapper;
        this.domainTemplateMapper = domainTemplateMapper;
        this.componentMapper = componentMapper;
        this.domainComponentMapper = domainComponentMapper;
        this.deviceModelMapper = deviceModelMapper;
        this.domainDeviceModelMapper = domainDeviceModelMapper;
        this.storedFileMapper = storedFileMapper;
        this.fileService = fileService;
    }

    public ScenarioJson addScenarioJson(String scenarioId, String scenarioName, String domainId, String mapPath, List<Map<String,String>> mapList)
    {
        ScenarioJson scenarioJson = new ScenarioJson();
        scenarioJson.setScenarioId(scenarioId);
        scenarioJson.setScenarioName(scenarioName);
        scenarioJson.setDomainId(domainId);
        scenarioJson.setMapPath(mapPath);
        scenarioJson.setMaplist(mapList);

        return scenarioJson;
    }
    //获取领域基本信息json
    public ScenarioJson loadScenarioJson() throws IOException{
        File file = new File(CommonConfig.getWorkspacePath()+"SmartBuilding/PhysicalBuilding/PhysicalBuilding.sce"); //获取文件夹
        ObjectMapper objectMapper = new ObjectMapper();
        JsonNode rootNode = objectMapper.readTree(file);

        //JsonNode ScenarioNodeList = rootNode.path("");
        String scenarioId = rootNode.path("scenarioId").asText();
        String scenarioName = rootNode.path("scenarioName").asText();
        String domainId = rootNode.path("domainId").asText();

        JsonNode mapNodeList = rootNode.path("map");
        String mapPath = mapNodeList.path("mapPath").asText();
        JsonNode mapListNodeList = mapNodeList.path("mapList");

        List<Map<String,String>> mapList = new ArrayList<>();
        for(JsonNode mapListNode : mapListNodeList){
            //声明楼层字典存储楼层信息
            Map<String,String> map_imf = new HashMap<>();
            Iterator<Map.Entry<String, JsonNode>> fieldsIterator = mapListNode.fields();
            while (fieldsIterator.hasNext()){
                Map.Entry<String, JsonNode> field = fieldsIterator.next();
                map_imf.put(field.getKey(), field.getValue().asText());
            }
            mapList.add(map_imf);
        }

        return addScenarioJson(scenarioId, scenarioName,domainId,mapPath,mapList);
    }

    public List<Scene> getSceneList(Long domainId){
        return sceneMapper.selectByDomainId(domainId);
    }
    
    /**
     * 获取所有场景列表
     * @return 所有场景列表
     */
    public List<Scene> getAllScenes(){
        return sceneMapper.selectAll();
    }

    public Scene getSceneById (Long sceneId){
        return sceneMapper.selectBySceneIdValue(sceneId);
    }

    public Scene createScene(NewScene newScene){
        String code = newScene.getCode() == null ? "" : newScene.getCode().trim();
        String name = newScene.getName() == null ? "" : newScene.getName().trim();
        if (code.isEmpty()) {
            throw new IllegalArgumentException("场景编码不能为空");
        }
        if (name.isEmpty()) {
            throw new IllegalArgumentException("场景名称不能为空");
        }
        if (newScene.getDomainId() == null) {
            throw new IllegalArgumentException("领域ID不能为空");
        }
        if (newScene.getSceneId() == null || newScene.getSceneId() <= 0) {
            throw new IllegalArgumentException("场景ID不能为空");
        }
        Domain domain = domainMapper.selectById(newScene.getDomainId());
        if (domain == null) {
            throw new IllegalArgumentException("领域不存在");
        }

        if (sceneMapper.selectBySceneIdValue(newScene.getSceneId()) != null) {
            throw new IllegalArgumentException("场景ID已存在");
        }
        Scene existingScene = sceneMapper.selectBySceneCode(code);
        if (existingScene != null) {
            throw new IllegalArgumentException("场景已存在");
        }

        Scene scene = new Scene();
        scene.setSceneId(newScene.getSceneId());
        scene.setSceneCode(code);
        scene.setSceneName(name);
        scene.setSceneDescription(newScene.getDescription());
        scene.setStatus(normalizeStatus(newScene.getStatus()));
        scene.setDomainId(newScene.getDomainId());
        if(newScene.getLocation()!=null){
            scene.setLongitude(newScene.getLocation().getLng());
            scene.setLatitude(newScene.getLocation().getLat());
        }
        Date now = new Date();
        scene.setCreateTime(now);
        scene.setUpdateTime(now);
        scene.setUrl(newScene.getUrl());
        scene.setImageUrl(newScene.getImageUrl());
        scene.setPolygon(newScene.getPolygon());
        sceneMapper.insert(scene);
        return scene;
    }

    public Scene changeScene(Long id, NewScene newScene){

        Scene existingScene = sceneMapper.selectBySceneIdValue(id);
        if (existingScene == null) {
            throw new IllegalArgumentException("场景不存在");
        }

        String code = newScene.getCode() == null ? "" : newScene.getCode().trim();
        String name = newScene.getName() == null ? "" : newScene.getName().trim();
        if (code.isEmpty()) {
            throw new IllegalArgumentException("场景编码不能为空");
        }
        if (name.isEmpty()) {
            throw new IllegalArgumentException("场景名称不能为空");
        }

        Scene sceneWithSameCode = sceneMapper.selectBySceneCode(code);
        if (sceneWithSameCode != null && !Objects.equals(sceneWithSameCode.getSceneId(), id)) {
            throw new IllegalArgumentException("场景编码已存在");
        }

        existingScene.setSceneCode(code);
        existingScene.setSceneName(name);
        existingScene.setSceneDescription(newScene.getDescription());
        existingScene.setStatus(normalizeStatus(newScene.getStatus()));
        existingScene.setUrl(newScene.getUrl());
        if(newScene.getLocation() != null){
            existingScene.setLongitude(newScene.getLocation().getLng());
            existingScene.setLatitude(newScene.getLocation().getLat());
        }
        if(newScene.getImageUrl() != null){
            existingScene.setImageUrl(newScene.getImageUrl());
        }
        if(newScene.getPolygon() != null){
            existingScene.setPolygon(newScene.getPolygon());
        }
        if (newScene.getDomainId() != null) {
            Domain domain = domainMapper.selectById(newScene.getDomainId());
            if (domain == null) {
                throw new IllegalArgumentException("领域不存在");
            }
            existingScene.setDomainId(newScene.getDomainId());
        }
        existingScene.setUpdateTime(new Date());
        sceneMapper.updateBySceneIdValue(existingScene.getSceneId(), existingScene);
        return existingScene;
    }

    public void deleteSceneByID(Long id){
        sceneMapper.deleteBySceneIdValue(id);
    }

    public Object publishScene(ScenePubInfo pubInfo) {
        Scene existingScene = sceneMapper.selectBySceneIdValue(pubInfo.getSceneId());
        if (existingScene == null) {
            throw new RuntimeException("场景不存在");
        }

        String currentStatus = normalizeStatus(existingScene.getStatus());
        String targetStatus;
        if (Objects.equals(currentStatus, "0")) {
            targetStatus = "1";
        } else {
            targetStatus = "0";
        }
        
        String targetUrl = pubInfo.getUrl() != null ? pubInfo.getUrl() : existingScene.getUrl();

        Object result = existingScene;

        if (Objects.equals(targetStatus, "1")){
            SceneTemInfo exportInfo = buildSceneExportInfo(existingScene, targetUrl);
            writeSceneInfo(exportInfo);
            result = exportInfo;
        } else {
            // Unpublish - delete scene configuration file
            deleteSceneInfo(existingScene.getSceneCode());
        }

        existingScene.setStatus(targetStatus);
        existingScene.setUrl(targetUrl);
        existingScene.setUpdateTime(new Date());
        sceneMapper.updateBySceneIdValue(existingScene.getSceneId(), existingScene);

        return result;
    }

    private SceneTemInfo buildSceneExportInfo(Scene scene, String targetUrl) {
        SceneTemInfo exportInfo = new SceneTemInfo();
        
        NewScene sceneData = new NewScene();
        sceneData.setSceneId(scene.getSceneId());
        sceneData.setCode(scene.getSceneCode());
        sceneData.setName(scene.getSceneName());
        sceneData.setDescription(scene.getSceneDescription());
        sceneData.setStatus("1");
        sceneData.setUrl(targetUrl);
        sceneData.setDomainId(scene.getDomainId());
        if (scene.getLongitude() != null && scene.getLatitude() != null) {
            demo.lowcode.platform.dto.Location loc = new demo.lowcode.platform.dto.Location();
            loc.setLng(scene.getLongitude());
            loc.setLat(scene.getLatitude());
            sceneData.setLocation(loc);
        }
        sceneData.setImageUrl(scene.getImageUrl());
        sceneData.setPolygon(scene.getPolygon());
        sceneData.setImageRef(buildFileRefFromUrl(scene.getImageUrl()));
        exportInfo.setSceneData(sceneData);

        // Fetch Domain Information
        if (scene.getDomainId() != null) {
            Domain domain = domainMapper.selectById(scene.getDomainId());
            if (domain != null) {
                DomainTemInfo domainInfo = domainBusiness.buildDomainExportInfo(domain, null, DomainStatus.PUBLISHED.getCode(), domain.getUrl());
                exportInfo.setDomainInfo(domainInfo);
            }
        }
        
        // Fetch Area Tree
        List<Area> areas = areaBusiness.getAreaListByScene(scene.getSceneId());
        if (areas != null && !areas.isEmpty()) {
            List<NewArea> areaTree = buildAreaTree(areas);
            exportInfo.setAreaTree(areaTree);
        } else {
            exportInfo.setAreaTree(new ArrayList<>());
        }
        
        return exportInfo;
    }

    private List<NewArea> buildAreaTree(List<Area> allAreas) {
        List<NewArea> result = new ArrayList<>();
        ObjectMapper mapper = new ObjectMapper();

        Map<Long, NewArea> areaMap = new HashMap<>();
        for (Area area : allAreas) {
            NewArea newArea = mapper.convertValue(area, NewArea.class);
            // 显式设置区域逻辑ID，确保导出的是 area_id 而不是其他值
            newArea.setId(area.getId());
            newArea.setImageRef(buildFileRefFromUrl(area.getImage()));
            areaMap.put(area.getId(), newArea);
        }

        for (Area area : allAreas) {
            NewArea newArea = areaMap.get(area.getId());
            if (area.getParentId() == null || area.getParentId() == -1) {
                result.add(newArea);
            } else {
                NewArea parent = areaMap.get(area.getParentId());
                if (parent != null) {
                    if (parent.getChildren() == null) {
                        parent.setChildren(new ArrayList<>());
                    }
                    parent.getChildren().add(newArea);
                } else {
                    result.add(newArea); // If parent not found, add to root
                }
            }
        }
        return result;
    }

    public void writeSceneInfo(SceneTemInfo temInfo){
        try {
            ObjectMapper mapper = new ObjectMapper();
            mapper.findAndRegisterModules();
            mapper.enable(SerializationFeature.INDENT_OUTPUT); // 格式化 JSON

            // 计算目标路径
            String projectRoot = System.getProperty("user.dir"); // 获取项目根目录
            String targetDir = Paths.get(projectRoot,  "template", "scene").toString();
            // 确保目录存在
            File dir = new File(targetDir);
            if (!dir.exists()) {
                dir.mkdirs(); // 创建所有不存在的父目录
            }

            File file = new File(targetDir, temInfo.getSceneData().getCode()+".json");

            //写文件
            mapper.writeValue(file, temInfo);
        } catch (IOException e) {
            e.printStackTrace();
            throw new RuntimeException("保存场景配置失败 " + e.getMessage());
        }
    }

    public void deleteSceneInfo(String sceneCode) {
        try {
            String projectRoot = System.getProperty("user.dir");
            String targetDir = Paths.get(projectRoot, "template", "scene").toString();
            File file = new File(targetDir, sceneCode + ".json");

            if (file.exists()) {
                if (!file.delete()) {
                    throw new RuntimeException("文件删除失败: " + file.getAbsolutePath());
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("删除场景配置失败: " + e.getMessage(), e);
        }
    }

    public byte[] downloadScene(Long id) {
        return downloadScene(id, null);
    }

    public byte[] downloadScene(Long id, String userId) {
        Scene existScene = sceneMapper.selectBySceneIdValue(id);
        if (existScene == null) {
            throw new RuntimeException("场景不存在");
        }

        try {
            SceneTemInfo exportInfo = buildSceneExportInfo(existScene, existScene.getUrl());
            if (userId != null) {
                exportInfo.setUserId(userResources.normalizeUserId(userId));
                domainBusiness.filterExportInfo(exportInfo.getDomainInfo(), userId);
            }
            DomainPackageFiles packageFiles = buildScenePackageFiles(exportInfo);
            return buildScenePackageZip(existScene, exportInfo, packageFiles);
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("场景配置压缩包生成失败: " + e.getMessage(), e);
        }
    }

    private void appendSqlDirectory(ZipOutputStream zipOutputStream) throws IOException {
        Path sqlDir = getSqlDirectoryPath();
        if (!Files.exists(sqlDir) || !Files.isDirectory(sqlDir)) {
            return;
        }

        try (var stream = Files.walk(sqlDir)) {
            for (Path path : stream.filter(Files::isRegularFile).toList()) {
                Path relativePath = sqlDir.relativize(path);
                String entryName = "sql/" + relativePath.toString().replace('\\', '/');
                writeZipEntry(zipOutputStream, entryName, Files.readAllBytes(path));
            }
        }
    }

    private Path getSqlDirectoryPath() {
        String projectRoot = System.getProperty("user.dir");
        return Paths.get(projectRoot, "template", "sql");
    }

    private void writeZipEntry(ZipOutputStream zipOutputStream, String entryName, byte[] content) throws IOException {
        ZipEntry zipEntry = new ZipEntry(entryName);
        zipOutputStream.putNextEntry(zipEntry);
        zipOutputStream.write(content);
        zipOutputStream.closeEntry();
    }

    private DomainPackageFiles buildScenePackageFiles(SceneTemInfo exportInfo) {
        DomainPackageFiles files = new DomainPackageFiles();
        files.setVersion(1);
        ensurePackageFileList(files);
        Map<String, Long> refToId = new LinkedHashMap<>();

        if (exportInfo.getSceneData() != null) {
            collectFileReference(refToId, exportInfo.getSceneData().getImageUrl());
        }
        if (exportInfo.getDomainInfo() != null && exportInfo.getDomainInfo().getTemplates() != null) {
            for (NewTemplate template : exportInfo.getDomainInfo().getTemplates()) {
                collectFileReference(refToId, template.getExample_image_url());
                template.setImageRef(buildFileRefFromUrl(template.getExample_image_url()));
            }
        }
        if (exportInfo.getAreaTree() != null) {
            for (NewArea area : exportInfo.getAreaTree()) {
                collectAreaFileReferences(refToId, area);
            }
        }

        for (Map.Entry<String, Long> entry : refToId.entrySet()) {
            StoredFile storedFile = storedFileMapper.selectById(entry.getValue());
            if (storedFile == null || storedFile.getFileData() == null) {
                continue;
            }
            ExportedStoredFile exportedStoredFile = new ExportedStoredFile();
            exportedStoredFile.setRef(entry.getKey());
            exportedStoredFile.setSourceId(storedFile.getId());
            exportedStoredFile.setFileName(storedFile.getFileName());
            exportedStoredFile.setOriginalName(storedFile.getOriginalName());
            exportedStoredFile.setContentType(storedFile.getContentType());
            exportedStoredFile.setFileSize(storedFile.getFileSize());
            exportedStoredFile.setBizType(storedFile.getBizType());
            exportedStoredFile.setBizId(storedFile.getBizId());
            exportedStoredFile.setBlobPath(buildBlobPath(entry.getKey(), storedFile));
            exportedStoredFile.setSha256(calculateSha256(storedFile.getFileData()));
            files.getFiles().add(exportedStoredFile);
        }
        return files;
    }

    private byte[] buildScenePackageZip(Scene scene, SceneTemInfo exportInfo, DomainPackageFiles packageFiles) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        mapper.findAndRegisterModules();
        mapper.enable(SerializationFeature.INDENT_OUTPUT);
        List<TemplateExportInfo> boundTemplates = buildBoundTemplateExportList(exportInfo);
        collectTemplateFileReferences(packageFiles, boundTemplates);

        DomainPackageManifest manifest = new DomainPackageManifest();
        manifest.setUserId(exportInfo.getUserId());
        manifest.setVersion(1);
        manifest.setSceneCode(scene.getSceneCode());
        manifest.setExportedAt(OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        manifest.setIncludesDomain(true);
        manifest.setIncludesFiles(packageFiles.getFiles() != null && !packageFiles.getFiles().isEmpty());

        byte[] sceneJsonBytes = mapper.writeValueAsBytes(exportInfo);
        byte[] templatesJsonBytes = mapper.writeValueAsBytes(boundTemplates);
        byte[] filesJsonBytes = mapper.writeValueAsBytes(packageFiles);
        byte[] manifestJsonBytes = mapper.writeValueAsBytes(manifest);

        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
             ZipOutputStream zipOutputStream = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
            writeZipEntry(zipOutputStream, PACKAGE_MANIFEST_FILE, manifestJsonBytes);
            writeZipEntry(zipOutputStream, PACKAGE_SCENE_FILE, sceneJsonBytes);
            writeZipEntry(zipOutputStream, PACKAGE_TEMPLATES_FILE, templatesJsonBytes);
            writeZipEntry(zipOutputStream, PACKAGE_FILES_FILE, filesJsonBytes);
            if (packageFiles.getFiles() != null) {
                for (ExportedStoredFile storedFile : packageFiles.getFiles()) {
                    StoredFile source = storedFileMapper.selectById(storedFile.getSourceId());
                    if (source == null || source.getFileData() == null) {
                        continue;
                    }
                    writeZipEntry(zipOutputStream, storedFile.getBlobPath(), source.getFileData());
                }
            }
            appendSqlDirectory(zipOutputStream);
            zipOutputStream.finish();
            return outputStream.toByteArray();
        }
    }

    private List<TemplateExportInfo> buildBoundTemplateExportList(SceneTemInfo exportInfo) {
        if (exportInfo == null
                || exportInfo.getDomainInfo() == null
                || exportInfo.getDomainInfo().getTemplates() == null
                || exportInfo.getDomainInfo().getTemplates().isEmpty()) {
            return new ArrayList<>();
        }
        List<TemplateExportInfo> exportTemplates = new ArrayList<>();
        for (NewTemplate template : exportInfo.getDomainInfo().getTemplates()) {
            TemplateExportInfo exportTemplate = new TemplateExportInfo();
            exportTemplate.setTemplate_id(template.getTemplate_id());
            exportTemplate.setName(template.getName());
            exportTemplate.setTemplate_index(template.getTemplate_index());
            exportTemplate.setTemplate_description(template.getTemplate_description());
            exportTemplate.setTags(toJson(template.getTags()));
            exportTemplate.setExample_image_url(template.getExample_image_url());
            exportTemplate.setImageRef(buildFileRefFromUrl(template.getExample_image_url()));
            exportTemplate.setCode_url(template.getCode_url());
            exportTemplate.setRepository_url(template.getRepository_url());
            exportTemplate.setFile_source(template.getFile_source());
            exportTemplate.setSubmitter(template.getSubmitter());
            exportTemplate.setLicense(template.getLicense());
            exportTemplate.setCode_file(template.getCode_file());
            exportTemplates.add(exportTemplate);
        }
        return exportTemplates;
    }

    private void collectTemplateFileReferences(DomainPackageFiles packageFiles, List<TemplateExportInfo> templates) {
        if (templates == null || templates.isEmpty()) {
            return;
        }
        ensurePackageFileList(packageFiles);
        Set<String> existingRefs = packageFiles.getFiles().stream()
                .map(ExportedStoredFile::getRef)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        for (TemplateExportInfo template : templates) {
            Long fileId = extractFileId(template.getExample_image_url());
            if (fileId == null) {
                continue;
            }
            String ref = "file-" + fileId;
            template.setImageRef(ref);
            if (existingRefs.contains(ref)) {
                continue;
            }
            StoredFile storedFile = storedFileMapper.selectById(fileId);
            if (storedFile == null || storedFile.getFileData() == null) {
                continue;
            }
            ExportedStoredFile exportedStoredFile = new ExportedStoredFile();
            exportedStoredFile.setRef(ref);
            exportedStoredFile.setSourceId(storedFile.getId());
            exportedStoredFile.setFileName(storedFile.getFileName());
            exportedStoredFile.setOriginalName(storedFile.getOriginalName());
            exportedStoredFile.setContentType(storedFile.getContentType());
            exportedStoredFile.setFileSize(storedFile.getFileSize());
            exportedStoredFile.setBizType(storedFile.getBizType());
            exportedStoredFile.setBizId(storedFile.getBizId());
            exportedStoredFile.setBlobPath(buildBlobPath(ref, storedFile));
            exportedStoredFile.setSha256(calculateSha256(storedFile.getFileData()));
            packageFiles.getFiles().add(exportedStoredFile);
            existingRefs.add(ref);
        }
    }

    private ImportedScenePackage readScenePackage(InputStream inputStream) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        mapper.findAndRegisterModules();

        DomainPackageManifest manifest = null;
        SceneTemInfo sceneTemInfo = null;
        List<TemplateExportInfo> packageTemplates = new ArrayList<>();
        DomainPackageFiles packageFiles = null;
        Map<String, byte[]> blobBytes = new HashMap<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(inputStream, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zipInputStream.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String normalizedEntryName = normalizeZipEntryName(entry.getName());
                byte[] entryBytes = zipInputStream.readAllBytes();
                if (PACKAGE_MANIFEST_FILE.equals(normalizedEntryName)) {
                    manifest = mapper.readValue(entryBytes, DomainPackageManifest.class);
                } else if (PACKAGE_SCENE_FILE.equals(normalizedEntryName)) {
                    sceneTemInfo = mapper.readValue(entryBytes, SceneTemInfo.class);
                } else if (PACKAGE_TEMPLATES_FILE.equals(normalizedEntryName)) {
                    packageTemplates = mapper.readerForListOf(TemplateExportInfo.class).readValue(entryBytes);
                } else if (PACKAGE_FILES_FILE.equals(normalizedEntryName)) {
                    packageFiles = mapper.readValue(entryBytes, DomainPackageFiles.class);
                } else if (normalizedEntryName.startsWith(PACKAGE_BLOBS_DIR)) {
                    blobBytes.put(normalizedEntryName, entryBytes);
                }
            }
        }

        if (sceneTemInfo == null) {
            throw new RuntimeException("资源包缺少 scene.json");
        }
        if (packageFiles == null) {
            packageFiles = new DomainPackageFiles();
            packageFiles.setVersion(1);
        }
        ensurePackageFileList(packageFiles);
        applyManifestFallback(sceneTemInfo, manifest);

        ImportedScenePackage importedScenePackage = new ImportedScenePackage();
        importedScenePackage.setManifest(manifest);
        importedScenePackage.setSceneTemInfo(sceneTemInfo);
        importedScenePackage.setTemplates(packageTemplates);
        importedScenePackage.setFiles(packageFiles);
        importedScenePackage.setBlobBytes(blobBytes);
        return importedScenePackage;
    }

    private Map<String, String> importPackageFiles(DomainPackageFiles packageFiles, Map<String, byte[]> blobBytes) {
        Map<String, String> importedFileUrls = new HashMap<>();
        if (packageFiles == null || packageFiles.getFiles() == null) {
            System.out.println("[scene-import] importPackageFiles skipped: packageFiles or files is null");
            return importedFileUrls;
        }
        System.out.println("[scene-import] importPackageFiles start, files count=" + packageFiles.getFiles().size());
        for (ExportedStoredFile exportedFile : packageFiles.getFiles()) {
            String normalizedBlobPath = normalizeZipEntryName(exportedFile.getBlobPath());
            byte[] bytes = blobBytes.get(normalizedBlobPath);
            System.out.println("[scene-import] importing ref=" + exportedFile.getRef()
                    + ", blobPath=" + exportedFile.getBlobPath()
                    + ", normalizedBlobPath=" + normalizedBlobPath
                    + ", bytesFound=" + (bytes == null ? 0 : bytes.length));
            if (bytes == null || bytes.length == 0) {
                throw new RuntimeException("资源文件缺失: " + normalizedBlobPath);
            }
            if (exportedFile.getSha256() != null && !exportedFile.getSha256().isBlank()) {
                String actualSha256 = calculateSha256(bytes);
                if (!exportedFile.getSha256().equalsIgnoreCase(actualSha256)) {
                    throw new RuntimeException("资源文件校验失败: " + normalizedBlobPath);
                }
            }
            StoredFile storedFile = fileService.saveImportedFile(
                    exportedFile.getFileName(),
                    exportedFile.getOriginalName(),
                    exportedFile.getContentType(),
                    exportedFile.getFileSize(),
                    bytes,
                    exportedFile.getBizType(),
                    exportedFile.getBizId()
            );
            System.out.println("[scene-import] saved sys_file ref=" + exportedFile.getRef() + ", newId=" + storedFile.getId());
            importedFileUrls.put(exportedFile.getRef(), "/file/image/" + storedFile.getId());
        }
        System.out.println("[scene-import] importedFileUrls=" + importedFileUrls);
        return importedFileUrls;
    }

    private void importPackageTemplates(List<TemplateExportInfo> templates, Map<String, String> importedFileUrls) {
        if (templates == null || templates.isEmpty()) {
            return;
        }
        for (TemplateExportInfo templateInfo : templates) {
            if (templateInfo == null) {
                continue;
            }
            templateInfo.setExample_image_url(resolveImportedTemplateImageUrl(templateInfo, importedFileUrls));
            upsertTemplate(templateInfo);
        }
    }

    private void applyManifestFallback(SceneTemInfo sceneTemInfo, DomainPackageManifest manifest) {
        if (sceneTemInfo == null || sceneTemInfo.getSceneData() == null || manifest == null) {
            return;
        }
        if (sceneTemInfo.getUserId() == null) sceneTemInfo.setUserId(manifest.getUserId());
        String sceneCode = sceneTemInfo.getSceneData().getCode();
        if ((sceneCode == null || sceneCode.isBlank()) && manifest.getSceneCode() != null && !manifest.getSceneCode().isBlank()) {
            sceneTemInfo.getSceneData().setCode(manifest.getSceneCode());
        }
    }

    private void applyImportedFileUrls(SceneTemInfo sceneTemInfo, Map<String, String> importedFileUrls) {
        if (sceneTemInfo == null) {
            return;
        }
        if (sceneTemInfo.getSceneData() != null) {
            sceneTemInfo.getSceneData().setImageUrl(resolveImportedSceneImageUrl(sceneTemInfo.getSceneData(), importedFileUrls));
        }
        if (sceneTemInfo.getDomainInfo() != null && sceneTemInfo.getDomainInfo().getTemplates() != null) {
            for (NewTemplate template : sceneTemInfo.getDomainInfo().getTemplates()) {
                template.setExample_image_url(resolveImportedTemplateImageUrl(template, importedFileUrls));
            }
        }
        if (sceneTemInfo.getAreaTree() != null) {
            for (NewArea area : sceneTemInfo.getAreaTree()) {
                applyImportedAreaFileUrls(area, importedFileUrls);
            }
        }
    }

    private void collectFileReference(Map<String, Long> refToId, String imageUrl) {
        Long fileId = extractFileId(imageUrl);
        if (fileId == null) {
            return;
        }
        refToId.putIfAbsent("file-" + fileId, fileId);
    }

    private void collectAreaFileReferences(Map<String, Long> refToId, NewArea area) {
        if (area == null) {
            return;
        }
        collectFileReference(refToId, area.getImage());
        area.setImageRef(buildFileRefFromUrl(area.getImage()));
        if (area.getChildren() != null) {
            for (NewArea child : area.getChildren()) {
                collectAreaFileReferences(refToId, child);
            }
        }
    }

    private void applyImportedAreaFileUrls(NewArea area, Map<String, String> importedFileUrls) {
        if (area == null) {
            return;
        }
        area.setImage(resolveImportedAreaImageUrl(area, importedFileUrls));
        if (area.getChildren() != null) {
            for (NewArea child : area.getChildren()) {
                applyImportedAreaFileUrls(child, importedFileUrls);
            }
        }
    }

    private String resolveImportedAreaImageUrl(NewArea area) {
        return resolveImportedAreaImageUrl(area, Collections.emptyMap());
    }

    private String resolveImportedAreaImageUrl(NewArea area, Map<String, String> importedFileUrls) {
        if (area == null) {
            return null;
        }
        String imageRef = area.getImageRef();
        if (imageRef != null && !imageRef.isBlank()) {
            if (importedFileUrls.containsKey(imageRef)) {
                return importedFileUrls.get(imageRef);
            }
            throw new RuntimeException("区域图片资源未成功导入: " + imageRef);
        }
        return area.getImage();
    }

    private String resolveImportedSceneImageUrl(NewScene sceneData) {
        return resolveImportedSceneImageUrl(sceneData, Collections.emptyMap());
    }

    private String resolveImportedSceneImageUrl(NewScene sceneData, Map<String, String> importedFileUrls) {
        if (sceneData == null) {
            return null;
        }
        String imageRef = sceneData.getImageRef();
        if (imageRef != null && !imageRef.isBlank()) {
            if (importedFileUrls.containsKey(imageRef)) {
                return importedFileUrls.get(imageRef);
            }
            throw new RuntimeException("场景图片资源未成功导入: " + imageRef);
        }
        return sceneData.getImageUrl();
    }

    private String resolveImportedTemplateImageUrl(NewTemplate template, Map<String, String> importedFileUrls) {
        if (template == null) {
            return null;
        }
        String imageRef = template.getImageRef();
        if (imageRef != null && !imageRef.isBlank()) {
            if (importedFileUrls.containsKey(imageRef)) {
                return importedFileUrls.get(imageRef);
            }
            throw new RuntimeException("模板图片资源未成功导入: " + imageRef);
        }
        return template.getExample_image_url();
    }

    private String resolveImportedTemplateImageUrl(TemplateExportInfo template, Map<String, String> importedFileUrls) {
        if (template == null) {
            return null;
        }
        String imageRef = template.getImageRef();
        if (imageRef != null && !imageRef.isBlank()) {
            if (importedFileUrls.containsKey(imageRef)) {
                return importedFileUrls.get(imageRef);
            }
            throw new RuntimeException("模板图片资源未成功导入: " + imageRef);
        }
        return template.getExample_image_url();
    }

    private void ensurePackageFileList(DomainPackageFiles packageFiles) {
        if (packageFiles != null && packageFiles.getFiles() == null) {
            packageFiles.setFiles(new ArrayList<>());
        }
    }

    private String buildFileRefFromUrl(String imageUrl) {
        Long fileId = extractFileId(imageUrl);
        return fileId == null ? null : "file-" + fileId;
    }

    private String normalizeZipEntryName(String entryName) {
        if (entryName == null) {
            return null;
        }
        return entryName.replace('\\', '/');
    }

    private Long extractFileId(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return null;
        }
        Matcher matcher = IMAGE_FILE_URL_PATTERN.matcher(imageUrl.trim());
        if (!matcher.matches()) {
            return null;
        }
        return Long.parseLong(matcher.group(1));
    }

    private String buildBlobPath(String fileRef, StoredFile storedFile) {
        return PACKAGE_BLOBS_DIR + fileRef + resolveFileExtension(storedFile.getOriginalName(), storedFile.getFileName());
    }

    private String resolveFileExtension(String originalName, String fileName) {
        String candidate = originalName != null && originalName.contains(".") ? originalName : fileName;
        if (candidate == null) {
            return ".bin";
        }
        int index = candidate.lastIndexOf('.');
        return index >= 0 ? candidate.substring(index) : ".bin";
    }

    private String calculateSha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 不可用", e);
        }
    }

    private static class ImportedScenePackage {
        private DomainPackageManifest manifest;
        private SceneTemInfo sceneTemInfo;
        private List<TemplateExportInfo> templates;
        private DomainPackageFiles files;
        private Map<String, byte[]> blobBytes;

        public DomainPackageManifest getManifest() {
            return manifest;
        }

        public void setManifest(DomainPackageManifest manifest) {
            this.manifest = manifest;
        }

        public SceneTemInfo getSceneTemInfo() {
            return sceneTemInfo;
        }

        public void setSceneTemInfo(SceneTemInfo sceneTemInfo) {
            this.sceneTemInfo = sceneTemInfo;
        }

        public List<TemplateExportInfo> getTemplates() {
            return templates;
        }

        public void setTemplates(List<TemplateExportInfo> templates) {
            this.templates = templates;
        }

        public DomainPackageFiles getFiles() {
            return files;
        }

        public void setFiles(DomainPackageFiles files) {
            this.files = files;
        }

        public Map<String, byte[]> getBlobBytes() {
            return blobBytes;
        }

        public void setBlobBytes(Map<String, byte[]> blobBytes) {
            this.blobBytes = blobBytes;
        }
    }

    @Transactional
    public Scene importScene(MultipartFile file) {
        return importScene(file, null);
    }

    @Transactional
    public Scene importScene(MultipartFile file, String userId) {
        if (file == null || file.isEmpty()) {
            throw new RuntimeException("导入文件不能为空");
        }
        try {
            String originalFilename = file.getOriginalFilename();
            if (originalFilename != null && originalFilename.toLowerCase().endsWith(".zip")) {
                ImportedScenePackage importedPackage = readScenePackage(file.getInputStream());
                String effectiveUserId = userId != null ? userId : importedPackage.getSceneTemInfo().getUserId();
                if (effectiveUserId != null) effectiveUserId = userResources.normalizeUserId(effectiveUserId);
                Map<String, String> importedFileUrls = importPackageFiles(importedPackage.getFiles(), importedPackage.getBlobBytes());
                applyImportedFileUrls(importedPackage.getSceneTemInfo(), importedFileUrls);
                importPackageTemplates(importedPackage.getTemplates(), importedFileUrls);
                Scene scene = importScene(importedPackage.getSceneTemInfo(), effectiveUserId);
                if (effectiveUserId != null && importedPackage.getTemplates() != null) {
                    for (TemplateExportInfo value : importedPackage.getTemplates()) {
                        Template template = templateMapper.selectByTemplateId(value.getTemplate_id());
                        if (template != null) userResources.bind(effectiveUserId, "TEMPLATE", template.getId());
                    }
                }
                return scene;
            }

            ObjectMapper mapper = new ObjectMapper();
            mapper.findAndRegisterModules();
            SceneTemInfo sceneTemInfo = mapper.readValue(file.getInputStream(), SceneTemInfo.class);
            return importScene(sceneTemInfo, userId != null ? userId : sceneTemInfo.getUserId());
        } catch (IOException e) {
            throw new RuntimeException("场景配置解析失败: " + e.getMessage(), e);
        }
    }

    @Transactional
    public Scene importScene(SceneTemInfo sceneTemInfo) {
        return importScene(sceneTemInfo, sceneTemInfo == null ? null : sceneTemInfo.getUserId());
    }

    @Transactional
    public Scene importScene(SceneTemInfo sceneTemInfo, String userId) {
        if (sceneTemInfo == null || sceneTemInfo.getSceneData() == null) {
            throw new RuntimeException("场景配置不能为空");
        }

        NewScene sceneData = sceneTemInfo.getSceneData();
        if (userId != null) userId = userResources.normalizeUserId(userId);
        if (sceneData.getCode() == null || sceneData.getCode().trim().isEmpty()) {
            throw new RuntimeException("场景编码不能为空");
        }
        Long domainId = resolveImportedDomain(sceneTemInfo.getDomainInfo(), sceneData.getDomainId());
        sceneData.setDomainId(domainId);
        Scene scene = upsertImportedScene(sceneData);

        if (sceneTemInfo.getAreaTree() != null) {
            for (NewArea rootArea : sceneTemInfo.getAreaTree()) {
                importAreaTree(scene.getSceneId(), rootArea, -1L);
            }
        }
        if (userId != null) {
            userResources.bind(userId, "SCENE", scene.getSceneId());
            Domain domain = domainMapper.selectById(scene.getDomainId());
            domainBusiness.bindUserResources(userId, domain, sceneTemInfo.getDomainInfo());
        }
        return scene;
    }

    private Scene upsertImportedScene(NewScene sceneData) {
        Scene existingScene = sceneMapper.selectBySceneIdValue(sceneData.getSceneId());
        if (existingScene == null) {
            return createScene(sceneData);
        }

        String code = sceneData.getCode() == null ? "" : sceneData.getCode().trim();
        String name = sceneData.getName() == null ? "" : sceneData.getName().trim();
        if (code.isEmpty()) {
            throw new IllegalArgumentException("场景编码不能为空");
        }
        if (name.isEmpty()) {
            throw new IllegalArgumentException("场景名称不能为空");
        }

        Scene sceneWithSameCode = sceneMapper.selectBySceneCode(code);
        if (sceneWithSameCode != null && !Objects.equals(sceneWithSameCode.getSceneId(), existingScene.getSceneId())) {
            throw new IllegalArgumentException("场景编码已存在");
        }

        existingScene.setSceneCode(code);
        existingScene.setSceneName(name);
        existingScene.setSceneDescription(sceneData.getDescription());
        existingScene.setStatus(normalizeStatus(sceneData.getStatus()));
        existingScene.setDomainId(sceneData.getDomainId());
        existingScene.setUrl(sceneData.getUrl());
        if (sceneData.getLocation() != null) {
            existingScene.setLongitude(sceneData.getLocation().getLng());
            existingScene.setLatitude(sceneData.getLocation().getLat());
        } else {
            existingScene.setLongitude(null);
            existingScene.setLatitude(null);
        }
        existingScene.setImageUrl(sceneData.getImageUrl());
        existingScene.setPolygon(sceneData.getPolygon());
        existingScene.setUpdateTime(new Date());
        sceneMapper.updateBySceneIdValue(existingScene.getSceneId(), existingScene);
        return existingScene;
    }

    private Long resolveImportedDomain(DomainTemInfo domainInfo, Long fallbackDomainId) {
        if (domainInfo != null && domainInfo.getDomainData() != null) {
            String domainCode = domainInfo.getDomainData().getCode();
            if (domainCode == null || domainCode.trim().isEmpty()) {
                throw new RuntimeException("导出中的领域编码不能为空");
            }
            Domain existingDomain = domainMapper.getDomainByCode(domainCode.trim());
            if (existingDomain == null) {
                existingDomain = createImportedDomain(domainInfo);
            } else {
                syncImportedDomainResources(existingDomain, domainInfo);
            }
            return existingDomain.getDomainId();
        }
        if (fallbackDomainId == null) {
            throw new RuntimeException("场景缺少关联领域信息");
        }
        Domain domain = domainMapper.selectById(fallbackDomainId);
        if (domain == null) {
            throw new RuntimeException("场景关联领域不存在");
        }
        return domain.getDomainId();
    }

    private Domain createImportedDomain(DomainTemInfo domainInfo) {
        NewDomain domainData = domainInfo.getDomainData();
        Domain domain = new Domain();
        domain.setDomainCode(domainData.getCode());
        domain.setDomainName(domainData.getName());
        domain.setDomainDescription(domainData.getDescription());
        domain.setStatus(DomainStatus.normalizeCode(domainData.getStatus()));
        domain.setCodeEditor(domainData.getCodeEditor());
        domain.setModelEditor(domainData.getModelEditor());
        domain.setFramework(domainData.getBaseFramework());
        domain.setDsl(domainData.getDslStandard());
        domain.setUrl(domainData.getUrl());
        Date now = new Date();
        domain.setCreateTime(now);
        domain.setUpdateTime(now);
        domainMapper.insert(domain);
        syncImportedDomainResources(domain, domainInfo);
        return domain;
    }

    private void syncImportedDomainResources(Domain domain, DomainTemInfo domainInfo) {
        Long domainId = domain.getDomainId();

        if (domainInfo.getTemplates() != null) {
            for (NewTemplate templateInfo : domainInfo.getTemplates()) {
                Template template = upsertTemplate(templateInfo);
                if (template != null && template.getId() != null) {
                    try {
                        domainTemplateMapper.insertDomainTemplateRelation(domain.getDomainCode(), template.getTemplate_id());
                    } catch (Exception ignored) {
                    }
                }
            }
        }

        if (domainInfo.getComponents() != null) {
            for (ComponentDto componentInfo : domainInfo.getComponents()) {
                Component component = upsertComponent(componentInfo);
                if (component != null && component.getComponentId() != null
                        && domainComponentMapper.selectByDomainAndComponent(domainId, component.getComponentId()) == null) {
                    domainComponentMapper.batchInsertDomainComponents(domainId, java.util.Collections.singletonList(component.getComponentId()));
                }
            }
        }

        if (domainInfo.getDeviceTypes() != null) {
            for (DeviceModel deviceModelInfo : domainInfo.getDeviceTypes()) {
                DeviceModel deviceModel = upsertDeviceModel(deviceModelInfo);
                if (deviceModel != null && deviceModel.getId() != null
                        && domainDeviceModelMapper.selectByDomainAndDeviceModel(domainId, deviceModel.getId()) == null) {
                    domainDeviceModelMapper.insertDomainDeviceModelRelation(domainId, deviceModel.getId());
                }
            }
        }
    }

    private Template upsertTemplate(NewTemplate templateInfo) {
        if (templateInfo == null) {
            return null;
        }
        Template existing = null;
        if (templateInfo.getTemplate_id() != null) {
            existing = templateMapper.selectByTemplateId(templateInfo.getTemplate_id());
        }
        if (existing == null && templateInfo.getTemplate_id() != null) {
            // fallback: try by template_id again
        }
        if (existing == null) {
            existing = new Template();
        }
        if (templateInfo.getTemplate_id() != null) {
            existing.setTemplate_id(templateInfo.getTemplate_id());
        }
        existing.setName(templateInfo.getName());
        existing.setTemplate_index(templateInfo.getTemplate_index());
        existing.setTemplate_description(templateInfo.getTemplate_description());
        existing.setExample_image_url(templateInfo.getExample_image_url());
        existing.setCode_url(templateInfo.getCode_url());
        existing.setRepository_url(templateInfo.getRepository_url());
        existing.setFile_source(templateInfo.getFile_source());
        existing.setSubmitter(templateInfo.getSubmitter());
        existing.setLicense(templateInfo.getLicense());
        existing.setCode_file(templateInfo.getCode_file());
        // tags: DTO 是 Map，存为 JSON 字符串
        if (templateInfo.getTags() != null) {
            try {
                ObjectMapper mapper = new ObjectMapper();
                existing.setTags(mapper.writeValueAsString(templateInfo.getTags()));
            } catch (Exception e) {
                existing.setTags(null);
            }
        }
        existing.setCreated_at(templateInfo.getCreated_at());
        existing.setUpdated_at(templateInfo.getUpdated_at());
        if (existing.getId() == null) {
            templateMapper.insert(existing);
        } else {
            templateMapper.updateById(existing);
        }
        return existing;
    }

    private Template upsertTemplate(TemplateExportInfo templateInfo) {
        if (templateInfo == null) {
            return null;
        }
        Template existing = null;
        if (templateInfo.getTemplate_id() != null) {
            existing = templateMapper.selectByTemplateId(templateInfo.getTemplate_id());
        }
        if (existing == null) {
            existing = new Template();
        }
        if (templateInfo.getTemplate_id() != null) {
            existing.setTemplate_id(templateInfo.getTemplate_id());
        }
        existing.setName(templateInfo.getName());
        existing.setTemplate_index(templateInfo.getTemplate_index());
        existing.setTemplate_description(templateInfo.getTemplate_description());
        existing.setExample_image_url(templateInfo.getExample_image_url());
        existing.setCode_url(templateInfo.getCode_url());
        existing.setRepository_url(templateInfo.getRepository_url());
        existing.setFile_source(templateInfo.getFile_source());
        existing.setSubmitter(templateInfo.getSubmitter());
        existing.setLicense(templateInfo.getLicense());
        existing.setCode_file(templateInfo.getCode_file());
        existing.setTags(templateInfo.getTags());
        if (existing.getId() == null) {
            templateMapper.insert(existing);
        } else {
            templateMapper.updateById(existing);
        }
        return existing;
    }

    private Component upsertComponent(ComponentDto componentInfo) {
        if (componentInfo == null) {
            return null;
        }
        Component existing = null;
        if (componentInfo.getCode() != null && !componentInfo.getCode().isBlank()) {
            existing = componentMapper.selectByCode(componentInfo.getCode());
        }
        if (existing == null) {
            existing = new Component();
            existing.setCreateTime(new Date());
        }
        existing.setComponentCode(componentInfo.getCode());
        existing.setComponentName(componentInfo.getName());
        existing.setComponentDescription(componentInfo.getDescription());
        existing.setComponentType(componentInfo.getType());
        existing.setComponentPurpose(componentInfo.getPurpose());
        existing.setConstraints(buildComponentConstraintsJson(componentInfo));
        existing.setProperties(toJson(componentInfo.getProperties()));
        existing.setInputs(toJson(componentInfo.getInputs()));
        existing.setOutputs(toJson(componentInfo.getOutputs()));
        existing.setUpdateTime(new Date());
        if (existing.getComponentId() == null) {
            componentMapper.insert(existing);
        } else {
            componentMapper.updateById(existing);
        }
        return existing;
    }

    private DeviceModel upsertDeviceModel(DeviceModel deviceModelInfo) {
        if (deviceModelInfo == null) {
            return null;
        }
        DeviceModel existing = null;
        if (deviceModelInfo.getModelId() != null && !deviceModelInfo.getModelId().isBlank()) {
            existing = deviceModelMapper.selectByModelId(deviceModelInfo.getModelId());
        }
        if (existing == null) {
            existing = new DeviceModel();
            existing.setCreateTime(LocalDateTime.now());
        }
        existing.setModelId(deviceModelInfo.getModelId());
        existing.setModelName(deviceModelInfo.getModelName());
        existing.setProvider(deviceModelInfo.getProvider());
        existing.setCategory(deviceModelInfo.getCategory());
        if (deviceModelInfo.getModelIcon() != null) {
            existing.setModelIcon(deviceModelInfo.getModelIcon());
        }
        existing.setModel(deviceModelInfo.getModel());
        existing.setUpdateTime(LocalDateTime.now());
        if (existing.getId() == null) {
            deviceModelMapper.insert(existing);
        } else {
            deviceModelMapper.updateById(existing);
        }
        return existing;
    }

    private void importAreaTree(Long sceneId, NewArea areaInfo, Long parentId) {
        if (areaInfo == null) {
            return;
        }
        Long areaId = areaInfo.getId();
        Area area = areaId != null && areaId > 0 ? areaMapper.selectByAreaIdValue(areaId) : null;
        if (area == null) {
            area = new Area();
            area.setId(areaId != null && areaId > 0 ? areaId : IdWorker.getId());
        }
        area.setName(areaInfo.getName());
        area.setSceneId(sceneId);
        area.setDescription(areaInfo.getDescription());
        area.setImage(areaInfo.getImage());
        area.setPolygon(areaInfo.getPolygon());
        area.setParentId(parentId == null ? -1L : parentId);
        if (area.getId() == null) {
            area.setId(IdWorker.getId());
        }
        if (area.getPk() == null) {
            areaMapper.insert(area);
        } else {
            areaMapper.updateByAreaIdValue(area.getId(), area);
        }

        if (areaInfo.getChildren() != null) {
            for (NewArea child : areaInfo.getChildren()) {
                importAreaTree(sceneId, child, area.getId());
            }
        }
    }

    private String buildComponentConstraintsJson(ComponentDto componentInfo) {
        Map<String, Object> constraints = new LinkedHashMap<>();
        if (componentInfo.getInputConstraint() != null) {
            constraints.put("inputConstraint", componentInfo.getInputConstraint());
        }
        if (componentInfo.getOutputConstraint() != null) {
            constraints.put("outputConstraint", componentInfo.getOutputConstraint());
        }
        if (componentInfo.getStartConstraint() != null) {
            constraints.put("startConstraint", componentInfo.getStartConstraint());
        }
        if (componentInfo.getEndConstraint() != null) {
            constraints.put("endConstraint", componentInfo.getEndConstraint());
        }
        return toJson(constraints.isEmpty() ? null : constraints);
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            ObjectMapper mapper = new ObjectMapper();
            mapper.findAndRegisterModules();
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new RuntimeException("JSON 序列化失败: " + e.getMessage(), e);
        }
    }

    private String normalizeStatus(String status) {
        if (status == null) {
            return "0";
        }
        String value = status.trim().toLowerCase();
        if (value.isEmpty()) {
            return "0";
        }
        if (Objects.equals(value, "1") || Objects.equals(value, "published") || Objects.equals(value, "true")) {
            return "1";
        }
        return "0";
    }
}
