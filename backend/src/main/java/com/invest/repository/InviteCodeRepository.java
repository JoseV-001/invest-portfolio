package com.invest.repository;

import com.invest.domain.model.InviteCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InviteCodeRepository extends JpaRepository<InviteCode, Long> {
    Optional<InviteCode> findByCodeIgnoreCase(String code);
    List<InviteCode> findAllByOrderByCreatedAtDescIdDesc();
}
