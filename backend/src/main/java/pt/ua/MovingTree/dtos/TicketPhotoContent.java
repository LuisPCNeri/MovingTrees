package pt.ua.MovingTree.dtos;

public record TicketPhotoContent(byte[] content, String contentType) {
    public TicketPhotoContent {
        content = content.clone();
    }

    @Override
    public byte[] content() {
        return content.clone();
    }
}
