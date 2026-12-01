package resource;

/** Specialized equipment, possibly with several identical units. */
public class Equipment extends Resource {
    private final String equipmentType;

    public Equipment(String resourceId, String name, String equipmentType, int units) {
        super(resourceId, name, units);
        this.equipmentType = equipmentType;
    }

    public String getEquipmentType() { return equipmentType; }

    @Override
    public ResourceType getType() { return ResourceType.EQUIPMENT; }
}
