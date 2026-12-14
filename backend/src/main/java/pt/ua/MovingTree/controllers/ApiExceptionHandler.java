package pt.ua.MovingTree.controllers;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import pt.ua.MovingTree.dtos.ApiError;
import pt.ua.MovingTree.exceptions.DuplicateUsernameException;
import pt.ua.MovingTree.exceptions.DuplicateHubNameException;
import pt.ua.MovingTree.exceptions.AuthorizationDeniedException;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.HubNotFoundException;
import pt.ua.MovingTree.exceptions.InvalidCredentialsException;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.InvalidTelemetryRangeException;
import pt.ua.MovingTree.exceptions.InvalidUserUpdateException;
import pt.ua.MovingTree.exceptions.InvalidMaintenanceTicketException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketNotFoundException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketConflictException;
import pt.ua.MovingTree.exceptions.MunicipalityFilterException;
import pt.ua.MovingTree.exceptions.NotificationNotFoundException;
import pt.ua.MovingTree.exceptions.PaymentMovementNotFoundException;
import pt.ua.MovingTree.exceptions.TechnicianNotFoundException;
import pt.ua.MovingTree.exceptions.TeamNotInMunicipalityException;
import pt.ua.MovingTree.exceptions.UnauthenticatedException;
import pt.ua.MovingTree.exceptions.UserNotFoundException;
import pt.ua.MovingTree.exceptions.VehicleTypeNotFoundException;
import pt.ua.MovingTree.exceptions.VehicleTypeInUseException;
import pt.ua.MovingTree.exceptions.DuplicateVehicleSerialException;
import pt.ua.MovingTree.exceptions.DuplicateVehicleTypeNameException;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.exceptions.InvalidVehicleStatusTransitionException;
import pt.ua.MovingTree.exceptions.VehicleActivationBlockedException;
import pt.ua.MovingTree.exceptions.SameHubTransferException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.exceptions.VehicleInUseException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.InvalidTripFilterException;
import pt.ua.MovingTree.exceptions.ReservationConflictException;
import pt.ua.MovingTree.exceptions.ReservationNotCancellableException;
import pt.ua.MovingTree.exceptions.ReservationNotFoundException;
import pt.ua.MovingTree.exceptions.ReservationRuleViolationException;
import pt.ua.MovingTree.exceptions.TripNotFoundException;
import pt.ua.MovingTree.exceptions.TripConflictException;
import pt.ua.MovingTree.exceptions.MunicipalityNotFoundException;
import pt.ua.MovingTree.exceptions.InvalidMunicipalRulesException;
import pt.ua.MovingTree.exceptions.InvalidDashboardPeriodException;
import pt.ua.MovingTree.exceptions.DashboardAlertNotFoundException;
import pt.ua.MovingTree.exceptions.TicketPhotoNotFoundException;
import pt.ua.MovingTree.exceptions.TicketPhotoStorageException;
import pt.ua.MovingTree.exceptions.TicketPhotoTooLargeException;
import pt.ua.MovingTree.exceptions.UnsupportedTicketPhotoTypeException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(InvalidDashboardPeriodException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleInvalidDashboardPeriod(InvalidDashboardPeriodException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(InvalidMunicipalRulesException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleInvalidMunicipalRules(InvalidMunicipalRulesException exception) {
        return new ApiError("Validation failed", Map.of("rules", exception.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleValidation(MethodArgumentNotValidException exception) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(error -> fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return new ApiError("Validation failed", fieldErrors);
    }

    @ExceptionHandler(UnsupportedTicketPhotoTypeException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleUnsupportedTicketPhotoType(UnsupportedTicketPhotoTypeException exception) {
        return new ApiError("Validation failed", Map.of("photo", exception.getMessage()));
    }

    @ExceptionHandler({TicketPhotoTooLargeException.class, MaxUploadSizeExceededException.class})
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    public ApiError handlePhotoTooLarge() {
        return ApiError.of("Photo must not exceed 5 MiB");
    }

    @ExceptionHandler(TicketPhotoStorageException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiError handleTicketPhotoStorageFailure() {
        return ApiError.of("Photo storage is unavailable");
    }

    @ExceptionHandler(MunicipalityFilterException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiError handleMunicipalityFilterFailure() {
        return ApiError.of("Municipality isolation is unavailable");
    }

    @ExceptionHandler(InvalidVehicleAssignmentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleInvalidVehicleAssignment(InvalidVehicleAssignmentException exception) {
        return new ApiError(exception.getMessage(), Map.of(exception.getField(), exception.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleUnreadableBody() {
        return ApiError.of("Invalid request body");
    }

    @ExceptionHandler(InvalidPagingException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleInvalidPaging(InvalidPagingException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(InvalidTripFilterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleInvalidTripFilter(InvalidTripFilterException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(InvalidTelemetryRangeException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleInvalidTelemetryRange(InvalidTelemetryRangeException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(InvalidUserUpdateException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleInvalidUserUpdate(InvalidUserUpdateException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(InvalidMaintenanceTicketException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleInvalidMaintenanceTicket(InvalidMaintenanceTicketException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleInvalidParameter() {
        return ApiError.of("Invalid request parameter");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleMissingParameter(MissingServletRequestParameterException exception) {
        return ApiError.of("Missing required parameter: " + exception.getParameterName());
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ApiError handleInvalidCredentials(InvalidCredentialsException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(UnauthenticatedException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ApiError handleUnauthenticated(UnauthenticatedException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler({
        UserNotFoundException.class,
        MunicipalityNotFoundException.class,
        VehicleTypeNotFoundException.class,
        VehicleNotFoundException.class,
        HubNotFoundException.class,
        ReservationNotFoundException.class,
        TripNotFoundException.class,
        MaintenanceTicketNotFoundException.class,
        NotificationNotFoundException.class,
        PaymentMovementNotFoundException.class,
        DashboardAlertNotFoundException.class,
        TechnicianNotFoundException.class,
        TicketPhotoNotFoundException.class
    })
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiError handleNotFound(RuntimeException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(TeamNotInMunicipalityException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleTeamMismatch(TeamNotInMunicipalityException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ApiError handleForbidden(ForbiddenOperationException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(AuthorizationDeniedException.class)
    public ResponseEntity<Void> handleAuthorizationDenied() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    @ExceptionHandler({
        DuplicateUsernameException.class, DataIntegrityViolationException.class, TripConflictException.class
    })
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleConflict(RuntimeException exception) {
        if (exception instanceof DuplicateUsernameException || exception instanceof TripConflictException) {
            return ApiError.of(exception.getMessage());
        }
        return ApiError.of("User conflicts with existing data");
    }

    @ExceptionHandler(DuplicateVehicleTypeNameException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleDuplicateVehicleTypeName(DuplicateVehicleTypeNameException exception) {
        return new ApiError(exception.getMessage(), Map.of("name", "must be unique"));
    }

    @ExceptionHandler(DuplicateHubNameException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleDuplicateHubName(DuplicateHubNameException exception) {
        return new ApiError(exception.getMessage(), Map.of("name", "must be unique within the municipality"));
    }

    @ExceptionHandler(VehicleTypeInUseException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleVehicleTypeInUse(VehicleTypeInUseException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler({VehicleInUseException.class, SameHubTransferException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleVehicleInUse(RuntimeException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(InvalidVehicleStatusTransitionException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleInvalidVehicleStatusTransition(InvalidVehicleStatusTransitionException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(VehicleActivationBlockedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleVehicleActivationBlocked(VehicleActivationBlockedException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(InvalidReservationPeriodException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleInvalidReservationPeriod(InvalidReservationPeriodException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(ReservationRuleViolationException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ApiError handleReservationRuleViolation(ReservationRuleViolationException exception) {
        return new ApiError(exception.getMessage(), Map.of("reason", exception.getMessage()));
    }

    @ExceptionHandler(ReservationConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleReservationConflict(ReservationConflictException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(ReservationNotCancellableException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleReservationNotCancellable(ReservationNotCancellableException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(MaintenanceTicketConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleMaintenanceTicketConflict(MaintenanceTicketConflictException exception) {
        return ApiError.of(exception.getMessage());
    }

    @ExceptionHandler(DuplicateVehicleSerialException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleDuplicateVehicleSerial(DuplicateVehicleSerialException exception) {
        return new ApiError(exception.getMessage(), Map.of("uniqueSerial", "must be unique"));
    }
}
