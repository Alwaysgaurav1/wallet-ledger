package com.example.wallet.repository

import com.example.wallet.domain.Wallet
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.Optional

interface WalletRepository : JpaRepository<Wallet, Long> {
    fun findByUserId(userId: String): Optional<Wallet>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.id = :id")
    fun findByIdForUpdate(@Param("id") id: Long): Optional<Wallet>
}
