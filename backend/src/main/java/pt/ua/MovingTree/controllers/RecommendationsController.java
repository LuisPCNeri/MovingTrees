package pt.ua.MovingTree.controllers;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.CreateRecommendationRequest;
import pt.ua.MovingTree.dtos.RecommendationResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.RecommendationService;

@RestController
@RequestMapping("/recommendations")
public class RecommendationsController {
    private final RecommendationService recommendationService;

    public RecommendationsController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @PostMapping
    @RequiresPermission(Permission.VEHICLE_RECOMMENDATION)
    public RecommendationResponse recommend(@Valid @RequestBody CreateRecommendationRequest request) {
        return recommendationService.recommend(request);
    }
}
