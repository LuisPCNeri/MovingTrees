package pt.ua.MovingTree.controllers;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.MunicipalRulesResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.MunicipalRulesService;

@RestController
@RequestMapping("/municipalities/me/rules")
public class MunicipalRulesController {
    private final MunicipalRulesService rulesService;

    public MunicipalRulesController(MunicipalRulesService rulesService) {
        this.rulesService = rulesService;
    }

    @GetMapping
    @RequiresPermission(Permission.MUNICIPAL_RULES_VIEW)
    public MunicipalRulesResponse current() {
        return rulesService.currentMine();
    }

}
