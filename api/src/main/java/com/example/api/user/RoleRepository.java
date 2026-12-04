package com.example.api.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, UUID> {

    List<Role> findByTenantIdIsNull();

    Optional<Role> findByTenantIdIsNullAndCode(String code);
}
