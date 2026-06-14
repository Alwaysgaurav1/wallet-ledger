package com.example.wallet.exception

class InsufficientBalanceException(message: String) : RuntimeException(message)

class CurrencyMismatchException(message: String) : RuntimeException(message)

class WalletNotFoundException(message: String) : RuntimeException(message)

class DuplicateRequestException(message: String) : RuntimeException(message)

class InvalidAmountException(message: String) : RuntimeException(message)
