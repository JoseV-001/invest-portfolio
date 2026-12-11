package com.invest.repository;

import com.invest.domain.model.DividendEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface DividendEntryRepository extends JpaRepository<DividendEntry, Long> {

    List<DividendEntry> findByCompetenceOrderByPaymentDateDescIdDesc(String competence);

    List<DividendEntry> findByCompetenceInOrderByPaymentDateDescIdDesc(Collection<String> competences);

    List<DividendEntry> findAllByOrderByPaymentDateDescIdDesc();
}
