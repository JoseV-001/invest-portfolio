package com.invest.repository;

import com.invest.domain.enums.TransactionType;
import com.invest.domain.model.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    @Query("SELECT t FROM Transaction t JOIN FETCH t.asset JOIN FETCH t.portfolio WHERE t.portfolio.id = :portfolioId ORDER BY t.transactionDate DESC")
    List<Transaction> findByPortfolioIdOrderByTransactionDateDesc(@Param("portfolioId") Long portfolioId);

    @Query("SELECT t FROM Transaction t JOIN FETCH t.asset WHERE t.portfolio.id = :portfolioId ORDER BY t.transactionDate ASC")
    List<Transaction> findByPortfolioIdWithAssetAsc(@Param("portfolioId") Long portfolioId);

    @Query("SELECT t FROM Transaction t WHERE t.transactionDate >= :startInclusive AND t.transactionDate < :endExclusive")
    List<Transaction> findByTransactionDateRange(
            @Param("startInclusive") Instant startInclusive,
            @Param("endExclusive") Instant endExclusive);

    @Query("SELECT t FROM Transaction t WHERE t.portfolio.owner.id = :userId AND t.transactionDate >= :startInclusive AND t.transactionDate < :endExclusive")
    List<Transaction> findByOwnerIdAndTransactionDateRange(
            @Param("userId") Long userId,
            @Param("startInclusive") Instant startInclusive,
            @Param("endExclusive") Instant endExclusive);

    List<Transaction> findByPortfolioIdAndAssetIdOrderByTransactionDateAsc(Long portfolioId, Long assetId);

    void deleteByPortfolioIdAndAssetId(Long portfolioId, Long assetId);
}
