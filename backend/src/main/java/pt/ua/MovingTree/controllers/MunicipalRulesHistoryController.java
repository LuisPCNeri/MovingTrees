package pt.ua.MovingTree.controllers;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.MunicipalRulesResponse;
import pt.ua.MovingTree.services.MunicipalRulesService;

@RestController
@RequestMapping("/municipalities/me/rules/history")
public class MunicipalRulesHistoryController {
    private final MunicipalRulesService rulesService;

    public MunicipalRulesHistoryController(MunicipalRulesService rulesService) {
        this.rulesService = rulesService;
    }

    @GetMapping
    public List<MunicipalRulesResponse> history() {
        return rulesService.historyMine();
    }
}
