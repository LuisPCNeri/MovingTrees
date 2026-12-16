package pt.ua.MovingTree.dtos;

public record HubOccupancyOverviewRow(
        Long id,
        String name,
        String municipality,
        long occupancy,
        Integer minOccupancy,
        Integer maxOccupancy) {
}
