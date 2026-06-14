package com.example.wallet.repository

import com.example.wallet.domain.IdempotentRequest
import org.springframework.data.jpa.repository.JpaRepository

interface IdempotentRequestRepository : JpaRepository<IdempotentRequest, String>
