package pl.rynek.identity.address;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "addresses")
public class Address {

    @Id
    private UUID id;

    @Column(name = "user_id")
    private UUID userId;

    private String label;

    @Column(name = "full_name")
    private String fullName;

    private String phone;

    private String street;

    @Column(name = "postal_code")
    private String postalCode;

    private String city;

    @Column(name = "is_default")
    private boolean isDefault;

    @Column(name = "created_at")
    private Instant createdAt;

    protected Address() {
    }

    Address(UUID userId, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.createdAt = createdAt;
    }

    void change(String label, String fullName, String phone, String street, String postalCode, String city) {
        this.label = label;
        this.fullName = fullName;
        this.phone = phone;
        this.street = street;
        this.postalCode = postalCode;
        this.city = city;
    }

    void markDefault(boolean isDefault) {
        this.isDefault = isDefault;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getLabel() {
        return label;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPhone() {
        return phone;
    }

    public String getStreet() {
        return street;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public String getCity() {
        return city;
    }

    public boolean isDefault() {
        return isDefault;
    }
}
