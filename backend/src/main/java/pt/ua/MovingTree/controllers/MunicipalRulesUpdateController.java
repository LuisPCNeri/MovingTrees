package pt.ua.MovingTree.controllers;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.MunicipalRulesResponse;
import pt.ua.MovingTree.dtos.UpdateMunicipalRulesRequest;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.MunicipalRulesService;

@RestController
@RequestMapping("/municipalities/me/rules")
public class MunicipalRulesUpdateController {
    private final MunicipalRulesService rulesService;

    public MunicipalRulesUpdateController(MunicipalRulesService rulesService) {
        this.rulesService = rulesService;
    }

    @PutMapping
    @RequiresPermission(Permission.MUNICIPAL_RULES_MANAGE)
    public MunicipalRulesResponse createVersion(@Valid @RequestBody UpdateMunicipalRulesRequest request) {
        return rulesService.createVersionMine(request);
    }
}
