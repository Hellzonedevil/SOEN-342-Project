package resource;

/** A specific examination or procedure room; only one appointment can use it at a time. */
public class Room extends Resource {
    private final String roomNumber;

    public Room(String resourceId, String name, String roomNumber) {
        super(resourceId, name, 1);
        this.roomNumber = roomNumber;
    }

    public String getRoomNumber() { return roomNumber; }

    @Override
    public ResourceType getType() { return ResourceType.ROOM; }
}
