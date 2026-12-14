package com.hadee.crowdfunding_platform.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.hadee.crowdfunding_platform.entity.User;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    // Adds one try only while under the limit. Returns 0 when the limit is reached.
    @Modifying
    @Query("update User u set u.emailCodeAttempts = u.emailCodeAttempts + 1 "
            + "where u.id = :id and u.emailCodeAttempts < :max")
    int useOneAttempt(@Param("id") Long id, @Param("max") int max);
}