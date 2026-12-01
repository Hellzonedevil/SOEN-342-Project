package resource;

/** A quantity of one resource that every appointment for a given service needs. */
public class ResourceRequirement {
    private final String serviceId;
    private final Resource resource;
    private final int quantity;

    public ResourceRequirement(String serviceId, Resource resource, int quantity) {
        if (serviceId == null || resource == null || quantity <= 0) {
            throw new IllegalArgumentException("A requirement needs a service, a resource and a positive quantity");
        }
        this.serviceId = serviceId;
        this.resource = resource;
        this.quantity = quantity;
    }

    public String getServiceId() { return serviceId; }
    public Resource getResource() { return resource; }
    public int getQuantity() { return quantity; }

    @Override
    public String toString() {
        return resource.getName() + " x" + quantity;
    }
}
