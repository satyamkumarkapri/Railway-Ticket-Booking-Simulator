package com.railway.infrastructure.persistence.entity;

import com.railway.domain.enums.Gender;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "passengers")
public class PassengerEntity {

    @Id
    @Column(name = "passenger_id", length = 64, nullable = false)
    private String passengerId;

    @Column(name = "full_name", length = 80, nullable = false)
    private String fullName;

    @Column(name = "age", nullable = false)
    private int age;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", length = 16, nullable = false)
    private Gender gender;

    @Column(name = "contact_number", length = 10, nullable = false, unique = true)
    private String contactNumber;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PassengerEntity() {
    }

    public PassengerEntity(String passengerId,
                           String fullName,
                           int age,
                           Gender gender,
                           String contactNumber,
                           Instant createdAt) {
        this.passengerId = passengerId;
        this.fullName = fullName;
        this.age = age;
        this.gender = gender;
        this.contactNumber = contactNumber;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
    }

    public void updateProfile(String fullName, int age, Gender gender, String contactNumber) {
        this.fullName = fullName;
        this.age = age;
        this.gender = gender;
        this.contactNumber = contactNumber;
    }

    public String getPassengerId() { return passengerId; }
    public String getFullName() { return fullName; }
    public int getAge() { return age; }
    public Gender getGender() { return gender; }
    public String getContactNumber() { return contactNumber; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
}
