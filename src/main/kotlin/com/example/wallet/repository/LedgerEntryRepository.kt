package com.example.wallet.repository

import com.example.wallet.domain.LedgerEntry
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.math.BigDecimal

interface LedgerEntryRepository : JpaRepository<LedgerEntry, Long> {
    fun findAllByWalletIdOrderByCreatedAtDesc(walletId: Long): List<LedgerEntry>

    @Query("SELECT SUM(le.amount) FROM LedgerEntry le WHERE le.walletId = :walletId")
    fun sumAmountByWalletId(@Param("walletId") walletId: Long): BigDecimal?
}
