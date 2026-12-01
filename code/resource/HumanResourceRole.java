package resource;

/**
 * A human resource treated as a role (for example a nurse) rather than a named person.
 * The headcount is how many people in that role can assist at the same time.
 */
public class HumanResourceRole extends Resource {
    private final String roleName;

    public HumanResourceRole(String resourceId, String roleName, int headcount) {
        super(resourceId, roleName, headcount);
        this.roleName = roleName;
    }

    public String getRoleName() { return roleName; }

    @Override
    public ResourceType getType() { return ResourceType.HUMAN_ROLE; }
}
