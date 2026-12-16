package pt.ua.MovingTree.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import pt.ua.MovingTree.dtos.LogInRequest;
import pt.ua.MovingTree.dtos.SessionProfileResponse;
import pt.ua.MovingTree.dtos.UserResponse;
import pt.ua.MovingTree.exceptions.UnauthenticatedException;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.SessionProfileService;
import pt.ua.MovingTree.services.UserSignInService;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final UserSignInService userSignInService;
    private final SessionProfileService sessionProfileService;

    public AuthController(
            UserSignInService userSignInService,
            SessionProfileService sessionProfileService) {
        this.userSignInService = userSignInService;
        this.sessionProfileService = sessionProfileService;
    }

    @GetMapping("/me")
    public SessionProfileResponse currentProfile() {
        return sessionProfileService.currentProfile();
    }

    @PostMapping("/login")
    public ResponseEntity<UserResponse> login(@Valid @RequestBody LogInRequest logInRequest, HttpServletRequest httpRequest) {

        UserResponse uRep = userSignInService.signIn(logInRequest.username(), logInRequest.password());

        HttpSession session = httpRequest.getSession(true);
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, uRep.id());
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, uRep.role());
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, uRep.municipalityId());
        session.setAttribute(HttpSessionCallerContext.TEAM_ID_ATTRIBUTE, uRep.teamId());

        return ResponseEntity.ok(uRep);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(false);
        if (session == null || session.getAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE) == null) {
            throw new UnauthenticatedException();
        }
        session.invalidate();
        return ResponseEntity.noContent().build();
    }
}
