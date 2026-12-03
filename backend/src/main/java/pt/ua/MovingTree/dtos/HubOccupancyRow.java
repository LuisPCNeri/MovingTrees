package pt.ua.MovingTree.dtos;

public record HubOccupancyRow(
        Long id,
        String name,
        double latitude,
        double longitude,
        boolean greenSpace,
        String municipality,
        long occupancy) {
}
