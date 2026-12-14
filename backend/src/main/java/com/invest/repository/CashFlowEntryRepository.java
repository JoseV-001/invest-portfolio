package com.invest.repository;

import com.invest.domain.enums.CashFlowEntryType;
import com.invest.domain.model.CashFlowEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

@Repository
public interface CashFlowEntryRepository extends JpaRepository<CashFlowEntry, Long> {

    List<CashFlowEntry> findByCompetenceOrderByEntryDateDescIdDesc(String competence);

    List<CashFlowEntry> findByCompetenceInOrderByCompetenceAscEntryDateAsc(Collection<String> competences);

    List<CashFlowEntry> findByCompetenceAndRecurringTrueAndActiveRecurrenceTrueAndEntryTypeIn(
            String competence,
            Collection<CashFlowEntryType> entryTypes
    );

    boolean existsByCompetenceAndDescriptionIgnoreCaseAndEntryTypeAndAmount(
            String competence,
            String description,
            CashFlowEntryType entryType,
            BigDecimal amount
    );

    long deleteByInstallmentGroupId(String installmentGroupId);

    List<CashFlowEntry> findByUserIsNull();

    List<CashFlowEntry> findByUserIdAndCompetenceOrderByEntryDateDescIdDesc(Long userId, String competence);

    List<CashFlowEntry> findByUserIdAndCompetenceInOrderByCompetenceAscEntryDateAsc(Long userId, Collection<String> competences);

    List<CashFlowEntry> findByUserIdAndCompetenceAndRecurringTrueAndActiveRecurrenceTrueAndEntryTypeIn(
            Long userId,
            String competence,
            Collection<CashFlowEntryType> entryTypes
    );

    boolean existsByUserIdAndCompetenceAndDescriptionIgnoreCaseAndEntryTypeAndAmount(
            Long userId,
            String competence,
            String description,
            CashFlowEntryType entryType,
            BigDecimal amount
    );

    long deleteByUserIdAndInstallmentGroupId(Long userId, String installmentGroupId);
}
