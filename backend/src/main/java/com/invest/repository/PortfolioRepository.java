package com.invest.repository;

import com.invest.domain.model.Portfolio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PortfolioRepository extends JpaRepository<Portfolio, Long> {
    List<Portfolio> findByUserId(UUID userId);
    List<Portfolio> findByOwnerIsNull();
    List<Portfolio> findByOwnerIdOrderByIdAsc(Long ownerId);
    Optional<Portfolio> findByIdAndOwnerId(Long id, Long ownerId);
}
