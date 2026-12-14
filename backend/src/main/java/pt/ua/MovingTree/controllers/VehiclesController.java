package pt.ua.MovingTree.controllers;

import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.CreateVehicleRequest;
import pt.ua.MovingTree.dtos.MaintenanceInterventionResponse;
import pt.ua.MovingTree.dtos.VehicleResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.UpdateVehicleActivationRequest;
import pt.ua.MovingTree.dtos.UpdateVehicleRequest;
import pt.ua.MovingTree.dtos.VehicleAvailabilityLogResponse;
import pt.ua.MovingTree.dtos.VehicleAvailabilityResponse;
import pt.ua.MovingTree.dtos.VehicleStatusHistoryResponse;
import pt.ua.MovingTree.dtos.TelemetryHistoryResponse;
import pt.ua.MovingTree.dtos.TransferVehicleRequest;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.VehicleAvailabilityLogService;
import pt.ua.MovingTree.services.VehicleAvailabilityService;
import pt.ua.MovingTree.services.VehicleMaintenanceHistoryService;
import pt.ua.MovingTree.services.VehicleService;
import pt.ua.MovingTree.services.VehicleStatusHistoryService;
import pt.ua.MovingTree.services.telemetry.TelemetryHistoryService;

@RestController
@RequestMapping("/vehicles")
public class VehiclesController {
    private final VehicleService vehicleService;
    private final VehicleStatusHistoryService statusHistoryService;
    private final VehicleAvailabilityService availabilityService;
    private final VehicleAvailabilityLogService availabilityLogService;
    private final VehicleMaintenanceHistoryService maintenanceHistoryService;
    private final TelemetryHistoryService telemetryHistoryService;

    public VehiclesController(
            VehicleService vehicleService,
            VehicleStatusHistoryService statusHistoryService,
            VehicleAvailabilityService availabilityService,
            VehicleAvailabilityLogService availabilityLogService,
            VehicleMaintenanceHistoryService maintenanceHistoryService,
            TelemetryHistoryService telemetryHistoryService) {
        this.vehicleService = vehicleService;
        this.statusHistoryService = statusHistoryService;
        this.availabilityService = availabilityService;
        this.availabilityLogService = availabilityLogService;
        this.maintenanceHistoryService = maintenanceHistoryService;
        this.telemetryHistoryService = telemetryHistoryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(Permission.FLEET_MANAGE)
    public VehicleResponse register(@Valid @RequestBody CreateVehicleRequest request) {
        return vehicleService.register(request);
    }

    @GetMapping
    @RequiresPermission(Permission.FLEET_READ)
    public PagedResponse<VehicleResponse> list(
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) Long hubId,
            @RequestParam(required = false) Long typeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return vehicleService.list(status, hubId, typeId, page, size);
    }

    @GetMapping("/{id}")
    @RequiresPermission(Permission.FLEET_READ)
    public VehicleResponse getById(@PathVariable Long id) {
        return vehicleService.getById(id);
    }

    @GetMapping("/{id}/status-history")
    @RequiresPermission(Permission.FLEET_READ)
    public PagedResponse<VehicleStatusHistoryResponse> statusHistory(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return statusHistoryService.list(id, page, size);
    }

    @GetMapping("/{id}/maintenance-history")
    @RequiresPermission(Permission.FLEET_READ)
    public PagedResponse<MaintenanceInterventionResponse> maintenanceHistory(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return maintenanceHistoryService.list(id, page, size);
    }

    @GetMapping("/{id}/telemetry")
    @RequiresPermission(Permission.FLEET_READ)
    public TelemetryHistoryResponse telemetry(
            @PathVariable Long id,
            @RequestParam Instant from,
            @RequestParam Instant to,
            @RequestParam(required = false) TelemetryEventType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return telemetryHistoryService.history(id, from, to, type, page, size);
    }

    @GetMapping("/{id}/availability")
    @RequiresPermission(Permission.VEHICLE_AVAILABILITY)
    public VehicleAvailabilityResponse availability(
            @PathVariable Long id,
            @RequestParam Instant from,
            @RequestParam Instant to) {
        return availabilityService.getAvailability(id, from, to);
    }

    @GetMapping("/{id}/availability-log")
    @RequiresPermission(Permission.FLEET_READ)
    public PagedResponse<VehicleAvailabilityLogResponse> availabilityLog(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return availabilityLogService.list(id, page, size);
    }

    @PutMapping("/{id}")
    @RequiresPermission(Permission.FLEET_MANAGE)
    public VehicleResponse update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateVehicleRequest request) {
        return vehicleService.update(id, request);
    }

    @PatchMapping("/{id}/activation")
    @RequiresPermission(Permission.FLEET_MANAGE)
    public VehicleResponse changeActivation(
            @PathVariable Long id,
            @Valid @RequestBody UpdateVehicleActivationRequest request) {
        return vehicleService.changeActivation(id, request.active());
    }

    @PostMapping("/{id}/transfer")
    @RequiresPermission(Permission.FLEET_MANAGE)
    public VehicleResponse transfer(
            @PathVariable Long id,
            @Valid @RequestBody TransferVehicleRequest request) {
        return vehicleService.transfer(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequiresPermission(Permission.FLEET_MANAGE)
    public void delete(@PathVariable Long id) {
        vehicleService.delete(id);
    }
}
