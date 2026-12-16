package pt.ua.MovingTree.controllers;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.CreateVehicleTypeRequest;
import pt.ua.MovingTree.dtos.VehicleTypeResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.VehicleTypeService;

@RestController
@RequestMapping("/vehicle-types")
public class VehicleTypesController {
    private final VehicleTypeService vehicleTypeService;

    public VehicleTypesController(VehicleTypeService vehicleTypeService) {
        this.vehicleTypeService = vehicleTypeService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(Permission.VEHICLE_TYPE_MANAGE)
    public VehicleTypeResponse create(@Valid @RequestBody CreateVehicleTypeRequest request) {
        return vehicleTypeService.create(request);
    }

    @GetMapping
    @RequiresPermission(Permission.VEHICLE_TYPE_VIEW)
    public List<VehicleTypeResponse> list() {
        return vehicleTypeService.list();
    }

    @PutMapping("/{id}")
    @RequiresPermission(Permission.VEHICLE_TYPE_MANAGE)
    public VehicleTypeResponse update(
            @PathVariable Long id,
            @Valid @RequestBody CreateVehicleTypeRequest request) {
        return vehicleTypeService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequiresPermission(Permission.VEHICLE_TYPE_MANAGE)
    public void delete(@PathVariable Long id) {
        vehicleTypeService.delete(id);
    }
}
