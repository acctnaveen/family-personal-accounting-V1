            draftTransactions = root.requiredArray("draftTransactions").toList { item ->
                DraftTransactionEntity(
                    draftId = item.requiredString("draftId"),
                    sourceType = item.requiredString("sourceType"),
                    sourceFingerprint = item.nullableString("sourceFingerprint"),
                    originalMessage = item.nullableString("originalMessage"),
                    senderAddress = item.nullableString("senderAddress"),
                    bankName = item.nullableString("bankName"),
                    accountLast4 = item.nullableString("accountLast4"),
                    transactionReference = item.nullableString("transactionReference"),
                    transactionDate = item.getLong("transactionDate"),
                    amountPaise = item.getLong("amountPaise"),
                    currencyCode = item.requiredString("currencyCode"),
                    direction = item.requiredString("direction"),
                    merchantOrParty = item.nullableString("merchantOrParty"),
                    narration = item.requiredString("narration"),
                    status = item.requiredString("status"),
                    confidenceScore = item.getInt("confidenceScore"),
                    duplicateOfDraftId = item.nullableString("duplicateOfDraftId"),
                    createdAt = item.getLong("createdAt"),
                    updatedAt = item.getLong("updatedAt"),
                    postedVoucherId = item.nullableString("postedVoucherId")
                )
            }
