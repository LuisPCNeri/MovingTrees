package pt.ua.MovingTree.observability;

public final class ApiEndpointClassifier {
    public static final String AUTH = "auth";
    public static final String READ = "read";
    public static final String WRITE = "write";
    public static final String OTHER = "other";

    private ApiEndpointClassifier() {
    }

    public static String classify(String method, String route) {
        if ("/auth/login".equals(route) && "POST".equals(method)) {
            return AUTH;
        }
        if ("GET".equals(method)
                && ("/hubs".equals(route) || "/hubs/{hubId}/vehicles".equals(route))) {
            return READ;
        }
        if ("POST".equals(method) && "/recommendations".equals(route)) {
            return READ;
        }
        if ("POST".equals(method)
                && ("/reservations/immediate".equals(route)
                || "/reservations/{id}/cancel".equals(route)
                || "/trips".equals(route)
                || "/trips/{id}/end".equals(route))) {
            return WRITE;
        }
        return OTHER;
    }
}
