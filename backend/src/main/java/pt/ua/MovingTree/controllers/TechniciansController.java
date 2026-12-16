package pt.ua.MovingTree.controllers;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.TechnicianResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.TechnicianQueryService;

@RestController
@RequestMapping("/technicians")
public class TechniciansController {
    private final TechnicianQueryService queryService;

    public TechniciansController(TechnicianQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    @RequiresPermission(Permission.TECHNICIAN_LIST)
    public List<TechnicianResponse> list() {
        return queryService.list();
    }
}
