package demo.lowcode.platform.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import org.springframework.stereotype.Component;

import java.util.List;

@Data
@Component
@JsonIgnoreProperties(ignoreUnknown = true)
public class SceneTemInfo {
    private String userId;
    private NewScene sceneData;
    private DomainTemInfo domainInfo;
    private List<NewArea> areaTree;
}
