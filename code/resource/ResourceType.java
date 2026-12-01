package resource;

/** Discriminator of the resource hierarchy; also stored in the resource_type column (Single Table Inheritance). */
public enum ResourceType {
    ROOM,
    EQUIPMENT,
    HUMAN_ROLE
}
