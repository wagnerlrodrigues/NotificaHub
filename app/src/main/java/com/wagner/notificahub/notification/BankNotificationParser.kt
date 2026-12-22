package com.wagner.notificahub.notification

import java.text.Normalizer
import java.util.Locale
import java.util.regex.Pattern

/**
 * Resultado da interpretação de uma notificação financeira.
 * [amount] pode ser 0.0 quando o texto é transacional mas o valor não
 * aparece (a captura é guardada mesmo assim, para revisão manual).
 * [confidence] vai de 0 a 1: quanto do texto foi identificado.
 */
data class ParsedBankTransaction(
    val bankName: String,
    val amount: Double,
    val merchant: String,
    val category: String,
    val paymentMethod: String,
    val cardLastDigits: String? = null,
    val isExpense: Boolean = true,
    val confidence: Float = 1.0f,
    /** Pix enviado, Compra no crédito, Boleto pago, Salário, Estorno... */
    val transactionType: String = "Transação",
    /** Conta corrente, Poupança, Cartão de crédito, Carteira digital... */
    val accountType: String = "",
    /** Ex.: "3x de R$ 50,00" quando a compra é parcelada. */
    val installments: String? = null
)

object BankNotificationParser {

    private val BANK_PACKAGE_MAP = mapOf(
        "com.nu.production" to "Nubank",
        "br.com.nubank" to "Nubank",
        "com.nubank" to "Nubank",
        "com.itau" to "Itaú",
        "com.itau.personnalite" to "Itaú Personnalité",
        "com.itau.cartoes" to "Itaú Cartões",
        "com.itau.iti" to "Iti Itaú",
        "com.bradesco" to "Bradesco",
        "com.bradesco.cartoes" to "Bradesco Cartões",
        "com.bradesco.next" to "Next",
        "br.com.next" to "Next",
        "com.santander.app" to "Santander",
        "com.santander.way" to "Santander Way",
        "br.com.bb.android" to "Banco do Brasil",
        "br.com.intermedium" to "Banco Inter",
        "com.c6bank.app" to "C6 Bank",
        "br.gov.caixa.tem" to "Caixa Tem",
        "br.com.gabba.Caixa" to "Caixa Econômica",
        "com.picpay" to "PicPay",
        "com.mercadopago.wallet" to "Mercado Pago",
        "com.mercadolibre" to "Mercado Pago / Livre",
        "com.btg.pactual.banking" to "BTG Pactual",
        "com.stone.ton" to "Ton / Stone",
        "com.pagseguro" to "PagBank",
        "br.com.neon" to "Neon",
        "com.willfinance.willbank" to "Will Bank",
        "com.bancopan" to "Banco Pan",
        "com.bancooriginal" to "Banco Original",
        "br.com.original.bank" to "Banco Original",
        "com.infinitepay" to "InfinitePay",
        "br.com.sicoob.netbr" to "Sicoob",
        "br.com.sicredi.mobile" to "Sicredi",
        "com.xp.investimentos" to "XP Investimentos",
        "com.nuinvest" to "NuInvest",
        "com.nomad" to "Nomad",
        "com.wise" to "Wise",
        "br.com.recargapay" to "RecargaPay",
        "com.recargapay" to "RecargaPay",
        "br.com.99pay" to "99Pay",
        "com.ninetynine.pay" to "99Pay",
        "br.com.ame" to "Ame Digital",
        "com.amedigital" to "Ame Digital",
        "br.com.banrisul" to "Banrisul",
        "br.com.bnb" to "Banco do Nordeste",
        "br.com.bancoamazonia" to "Banco da Amazônia",
        "br.com.safra" to "Safra",
        "com.safra" to "Safra",
        "br.com.daycoval" to "Daycoval",
        "br.com.bmg" to "BMG",
        "br.com.crefisa" to "Crefisa",
        "br.com.agibank" to "Agibank",
        "com.agibank" to "Agibank",
        "br.com.cef" to "Caixa Econômica",
        "br.com.banestes" to "Banestes",
        "br.com.brb" to "BRB",
        "br.com.unicred" to "Unicred",
        "br.com.cresol" to "Cresol",
        "br.com.ailos" to "Ailos",
        "com.rico" to "Rico",
        "br.com.clear" to "Clear",
        "com.toro" to "Toro Investimentos",
        "br.com.modal" to "Modalmais",
        "com.digio" to "Digio",
        "br.com.digio" to "Digio",
        "com.trigg" to "Trigg",
        "br.com.portoseguro" to "Porto Seguro",
        "com.credicard" to "Credicard",
        "br.com.elo" to "Elo",
        "com.google.android.apps.walletnfcrel" to "Google Carteira",
        "com.samsung.android.spay" to "Samsung Wallet"
    )

    /** Assinaturas de banco no texto (normalizadas, sem acento). */
    private val BANK_TEXT_SIGNATURES = listOf(
        "nubank" to "Nubank", "nu pagamentos" to "Nubank",
        "itau" to "Itaú", "personnalite" to "Itaú Personnalité",
        "bradesco" to "Bradesco", "next:" to "Next",
        "santander" to "Santander",
        "banco do brasil" to "Banco do Brasil", "ourocard" to "Banco do Brasil",
        "banco inter" to "Banco Inter", "inter:" to "Banco Inter",
        "c6 bank" to "C6 Bank", "c6:" to "C6 Bank",
        "caixa tem" to "Caixa Tem", "caixa economica" to "Caixa Econômica",
        "picpay" to "PicPay", "mercado pago" to "Mercado Pago",
        "pagbank" to "PagBank", "pagseguro" to "PagBank",
        "neon" to "Neon", "will bank" to "Will Bank", "banco pan" to "Banco Pan",
        "banco original" to "Banco Original", "sicoob" to "Sicoob",
        "sicredi" to "Sicredi", "btg" to "BTG Pactual", "xp investimentos" to "XP Investimentos",
        "recargapay" to "RecargaPay", "99pay" to "99Pay", "ame digital" to "Ame Digital",
        "banrisul" to "Banrisul", "safra" to "Safra", "agibank" to "Agibank",
        "digio" to "Digio", "credicard" to "Credicard", "infinitepay" to "InfinitePay"
    )

    fun guessBankNameFromPackage(packageName: String): String =
        BANK_PACKAGE_MAP[packageName]
            ?: detectBankFromPackageName(packageName)
            ?: "Banco / Carteira"

    private fun detectBankFromPackageName(packageName: String): String? {
        val lower = packageName.lowercase(Locale.ROOT)
        return when {
            "nubank" in lower -> "Nubank"
            "itau" in lower -> "Itaú"
            "bradesco" in lower -> "Bradesco"
            "santander" in lower -> "Santander"
            "intermedium" in lower || ".inter" in lower -> "Banco Inter"
            "c6bank" in lower -> "C6 Bank"
            "caixa" in lower -> "Caixa"
            "picpay" in lower -> "PicPay"
            "mercadopago" in lower -> "Mercado Pago"
            "pagseguro" in lower || "pagbank" in lower -> "PagBank"
            "neon" in lower -> "Neon"
            "willbank" in lower -> "Will Bank"
            "bancopan" in lower -> "Banco Pan"
            "sicoob" in lower -> "Sicoob"
            "sicredi" in lower -> "Sicredi"
            "recargapay" in lower -> "RecargaPay"
            "99pay" in lower -> "99Pay"
            "banrisul" in lower -> "Banrisul"
            "agibank" in lower -> "Agibank"
            "safra" in lower -> "Safra"
            "digio" in lower -> "Digio"
            else -> null
        }
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    /** Palavras que indicam movimentação de verdade (não promoção/aviso). */
    private val TRANSACTION_HINTS = listOf(
        "compra", "aprovad", "pix", "transfer", "pagament", "pago", "paga",
        "debit", "credit", "fatura", "saque", "deposit", "recebid", "enviad",
        "estorno", "reembolso", "boleto", "recarga", "salario", "rendimento",
        "cashback", "tarifa", "juros", "parcela", "emprestimo", "financiamento",
        "aplicacao", "resgate", "cobranca", "assinatura", "ted", "doc",
        "qr code", "aproximacao", "vence", "vencimento", "limite", "saldo"
    )

    fun isFinancialApp(packageName: String, title: String, text: String): Boolean {
        if (BANK_PACKAGE_MAP.containsKey(packageName)) return true
        if (detectBankFromPackageName(packageName) != null) return true
        val combined = normalize("$title $text")
        if (BANK_TEXT_SIGNATURES.any { combined.contains(it.first) }) return true
        val hasMoney = combined.contains("r$") || combined.contains("brl")
        return hasMoney && TRANSACTION_HINTS.any { combined.contains(it) }
    }

    fun parse(packageName: String, title: String, text: String): ParsedBankTransaction? {
        return try {
            val combined = "$title - $text"
            val norm = normalize(combined)

            val bankFromPackage = BANK_PACKAGE_MAP[packageName]
                ?: detectBankFromPackageName(packageName)
            val bankName = bankFromPackage
                ?: BANK_TEXT_SIGNATURES.firstOrNull { norm.contains(it.first) }?.second
                ?: "Banco / Carteira"

            val type = detectTransactionType(norm)
            val amount = extractAmount(combined, norm)
            // Sem valor e sem cara de transação: promoção/aviso, ignora.
            if (amount == null && type == null) return null
            // Oferta de produto (ex.: "peça seu empréstimo pré-aprovado") não é
            // movimentação, mesmo contendo "aprovado" dentro de "pré-aprovado".
            if (isPromotionalOffer(norm)) return null

            val isExpense = detectIsExpense(norm, type)
            val paymentMethod = detectPaymentMethod(norm, type)
            val accountType = detectAccountType(norm, paymentMethod, bankName)
            val cardDigits = extractCardDigits(combined)
            val installments = extractInstallments(combined, norm)
            val merchant = extractMerchant(title, text, norm, type, bankName)
            val category = inferCategory(merchant, norm, type, isExpense)

            var confidence = 0.35f
            if (bankFromPackage != null) confidence += 0.25f
            else if (bankName != "Banco / Carteira") confidence += 0.15f
            if (amount != null && amount > 0) confidence += 0.25f
            if (type != null) confidence += 0.10f
            if (merchant.isNotBlank() && !merchant.startsWith("Transação")) confidence += 0.05f

            ParsedBankTransaction(
                bankName = bankName,
                amount = amount ?: 0.0,
                merchant = merchant.ifBlank { defaultMerchant(type, bankName) },
                category = category,
                paymentMethod = paymentMethod,
                cardLastDigits = cardDigits,
                isExpense = isExpense,
                confidence = confidence.coerceIn(0f, 1f),
                transactionType = type ?: "Transação",
                accountType = accountType,
                installments = installments
            )
        } catch (e: Throwable) {
            null
        }
    }

    private fun defaultMerchant(type: String?, bankName: String): String = when {
        type == null -> "Transação em $bankName"
        type.contains("Fatura") -> "Fatura $bankName"
        type.contains("Saque") -> "Saque $bankName"
        type.contains("Salário") -> "Salário"
        else -> "$type $bankName"
    }

    // ---------------------------------------------------------------- tipos

    private fun detectTransactionType(norm: String): String? = when {
        // Entradas específicas primeiro
        containsAny(norm, "estorno", "reembolso", "devolucao", "chargeback") -> "Estorno/Reembolso"
        containsAny(norm, "salario", "provento", "pagamento de salario") -> "Salário"
        containsAny(norm, "rendimento", "juros recebidos", "dividendo", "proventos de") -> "Rendimento"
        containsAny(norm, "cashback") -> "Cashback"
        containsAny(norm, "resgate") && containsAny(norm, "investimento", "cdb", "tesouro", "fundo", "poupanca") -> "Resgate de investimento"
        containsAny(norm, "aplicacao", "investiu", "aporte") -> "Aplicação/Investimento"
        containsAny(norm, "emprestimo") && containsAny(norm, "creditado", "aprovado", "liberado", "recebido") -> "Empréstimo recebido"
        containsAny(norm, "parcela") && containsAny(norm, "emprestimo", "financiamento", "consorcio") -> "Parcela de empréstimo/financiamento"
        // Pix
        "pix" in norm && containsAny(norm, "recebid", "recebeu", "entrou", "creditado") -> "Pix recebido"
        "pix" in norm && containsAny(norm, "enviad", "enviou", "pagou", "pagamento", "realizado", "feito") -> "Pix enviado"
        "pix" in norm && containsAny(norm, "agendad") -> "Pix agendado"
        "pix" in norm && containsAny(norm, "cobranca", "cobrado") -> "Cobrança Pix"
        "pix" in norm -> "Pix"
        // Transferências
        containsAny(norm, "ted", "doc") && containsAny(norm, "recebid", "creditado") -> "Transferência recebida (TED/DOC)"
        containsAny(norm, "ted", "doc", "transferencia") && containsAny(norm, "enviad", "realizada", "feita") -> "Transferência enviada"
        containsAny(norm, "transferencia recebida", "transferencia de", "recebeu uma transferencia") -> "Transferência recebida"
        // Boleto / contas
        "boleto" in norm && containsAny(norm, "pago", "pagamento", "quitado") -> "Boleto pago"
        "boleto" in norm && containsAny(norm, "recebid", "gerado", "emitido", "vence") -> "Boleto recebido"
        "boleto" in norm -> "Boleto"
        containsAny(norm, "fatura") && containsAny(norm, "paga", "pagamento", "quitado") -> "Pagamento de fatura"
        containsAny(norm, "fatura") && containsAny(norm, "fechou", "fechada", "vence", "vencimento", "disponivel") -> "Fatura fechada"
        containsAny(norm, "fatura") -> "Fatura"
        // Cartão
        containsAny(norm, "compra", "transacao") && containsAny(norm, "credito") -> "Compra no crédito"
        containsAny(norm, "compra", "transacao") && containsAny(norm, "debito") -> "Compra no débito"
        containsAny(norm, "compra aprovada", "compra realizada", "compra de", "compra no", "compra na", "compra em", "voce comprou", "gastou") -> "Compra"
        containsAny(norm, "compra negada", "compra recusada", "transacao negada", "nao aprovada") -> "Compra negada"
        containsAny(norm, "assinatura", "recorrencia", "renovacao") -> "Assinatura/Recorrência"
        // Conta
        containsAny(norm, "saque") -> "Saque"
        containsAny(norm, "deposito") && containsAny(norm, "recebid", "creditado", "entrou") -> "Depósito recebido"
        containsAny(norm, "deposito") -> "Depósito"
        containsAny(norm, "pagamento") && containsAny(norm, "recebid", "creditado") -> "Pagamento recebido"
        containsAny(norm, "pagamento realizado", "pagamento de", "voce pagou", "pagou") -> "Pagamento"
        containsAny(norm, "cobranca", "cobrado", "debito automatico") -> "Cobrança/Débito automático"
        containsAny(norm, "recarga") -> "Recarga"
        containsAny(norm, "tarifa", "taxa de", "anuidade", "iof") -> "Tarifa/Taxa"
        containsAny(norm, "juros") -> "Juros"
        containsAny(norm, "limite") && containsAny(norm, "aumentou", "liberado", "aprovado", "novo") -> "Limite liberado"
        containsAny(norm, "saldo") -> "Aviso de saldo"
        containsAny(norm, "aprovad", "realizad", "confirmad") -> "Transação aprovada"
        else -> null
    }

    private fun containsAny(norm: String, vararg words: String): Boolean =
        words.any { norm.contains(it) }

    /**
     * Oferta promocional de produto financeiro, sem movimentação concluída.
     * Ex.: "Oportunidade única! Peça seu empréstimo pré-aprovado..." (Mercado
     * Pago, 22/12/2026) — não pode virar "Empréstimo recebido".
     * Se o texto afirma que o dinheiro caiu/foi creditado, é transação real.
     */
    private fun isPromotionalOffer(norm: String): Boolean {
        val completedMovement = containsAny(
            norm, "creditado", "depositado", "caiu", "foi aprovado",
            "foi liberado", "recebido", "entrou na sua conta",
            "ja esta na sua conta", "disponivel na sua conta"
        )
        if (completedMovement) return false
        if (containsAny(norm, "pre-aprovado", "pre aprovado", "preaprovado",
                "pre-aprovada", "pre aprovada", "preaprovada")) return true
        val imperative = containsAny(
            norm, "peca", "solicite", "simule", "contrate", "aproveite"
        )
        val product = containsAny(
            norm, "emprestimo", "limite", "cartao", "credito", "financiamento"
        )
        return imperative && product
    }

    private fun detectIsExpense(norm: String, type: String?): Boolean {
        if (type != null) {
            val incomeTypes = listOf(
                "recebid", "Salário", "Rendimento", "Cashback",
                "Estorno", "Resgate", "Empréstimo recebido", "Depósito recebido"
            )
            if (incomeTypes.any { type.contains(it) }) return false
        }
        val incomeHints = listOf(
            "recebeu", "recebido", "recebida", "entrou na sua conta", "creditado",
            "credito em conta", "deposito recebido", "salario", "rendimento",
            "estorno", "reembolso", "cashback", "transferencia recebida",
            "pix recebido", "pagamento recebido", "foi depositado", "caiu na conta"
        )
        // "crédito" sozinho é cartão, não entrada; só conta com contexto acima.
        return incomeHints.none { norm.contains(it) }
    }

    private fun detectPaymentMethod(norm: String, type: String?): String = when {
        type != null && type.contains("Pix") -> "PIX"
        type != null && type.contains("Boleto") -> "Boleto"
        type != null && type.contains("Fatura") -> "Fatura de Cartão"
        containsAny(norm, "pix") -> "PIX"
        containsAny(norm, "boleto") -> "Boleto"
        containsAny(norm, "cartao de credito", "no credito", "credito") -> "Cartão de Crédito"
        containsAny(norm, "cartao de debito", "no debito", "debito") -> "Cartão de Débito"
        containsAny(norm, "qr code") -> "PIX"
        containsAny(norm, "aproximacao", "contactless") -> "Cartão de Crédito"
        containsAny(norm, "ted", "doc", "transferencia") -> "Transferência"
        containsAny(norm, "cartao") -> "Cartão de Crédito"
        containsAny(norm, "conta corrente", "conta poupanca", "saldo em conta") -> "Débito/Dinheiro"
        else -> "Débito/Dinheiro"
    }

    private fun detectAccountType(norm: String, paymentMethod: String, bankName: String): String = when {
        containsAny(norm, "conta poupanca", "poupanca") -> "Poupança"
        containsAny(norm, "conta salario") -> "Conta salário"
        containsAny(norm, "conta corrente") -> "Conta corrente"
        containsAny(norm, "conta de pagamento", "carteira digital", "saldo da carteira", "saldo picpay", "saldo mercado pago") -> "Carteira digital"
        containsAny(norm, "cartao de credito", "fatura") || paymentMethod == "Cartão de Crédito" ||
            paymentMethod == "Fatura de Cartão" -> "Cartão de crédito"
        containsAny(norm, "cartao de debito") || paymentMethod == "Cartão de Débito" -> "Cartão de débito"
        containsAny(norm, "conta") -> "Conta $bankName"
        else -> ""
    }

    // ---------------------------------------------------------------- valor

    private data class AmountCandidate(val value: Double, val start: Int, val context: String)

    /**
     * Acha o valor DA TRANSAÇÃO, não o saldo/limite que costuma vir junto.
     * Candidatos perto de "saldo", "limite", "disponível" são penalizados;
     * perto de "valor", "compra", "pix", "pagamento" são preferidos.
     */
    private fun extractAmount(original: String, norm: String): Double? {
        val candidates = mutableListOf<AmountCandidate>()
        // R$ 1.250,00 | R$45,90 | BRL 45.90 | 45,90 reais | valor de 45,90
        val money = Pattern.compile(
            "(?:r\\$|brl)\\s*([0-9]{1,3}(?:\\.[0-9]{3})*(?:,[0-9]{2})|[0-9]+(?:[.,][0-9]{2}))" +
                "|([0-9]{1,3}(?:\\.[0-9]{3})*,[0-9]{2}|[0-9]+,[0-9]{2})\\s*(?:reais|real)?",
            Pattern.CASE_INSENSITIVE
        )
        val m = money.matcher(original)
        while (m.find()) {
            val raw = m.group(1) ?: m.group(2) ?: continue
            val value = parseMoney(raw) ?: continue
            if (value <= 0) continue
            val from = maxOf(0, m.start() - 45)
            val to = minOf(norm.length, m.end() + 25)
            candidates += AmountCandidate(value, m.start(), norm.substring(from, to))
        }
        if (candidates.isEmpty()) {
            // "valor de 150" / "de 150 reais" sem centavos
            val plain = Pattern.compile(
                "(?:valor(?:\\s+de)?|total(?:\\s+de)?|de)\\s*(?:r\\$\\s*)?([0-9]{1,3}(?:\\.[0-9]{3})*|[0-9]+)\\s*(?:reais)?\\b",
                Pattern.CASE_INSENSITIVE
            )
            val pm = plain.matcher(original)
            while (pm.find()) {
                val value = parseMoney(pm.group(1) ?: continue) ?: continue
                if (value in 1.0..1_000_000.0) {
                    val from = maxOf(0, pm.start() - 30)
                    candidates += AmountCandidate(value, pm.start(), norm.substring(from, minOf(norm.length, pm.end() + 15)))
                }
            }
        }
        if (candidates.isEmpty()) return null

        fun score(c: AmountCandidate): Int {
            var s = 0
            val ctx = c.context
            if (containsAny(ctx, "saldo", "limite disponivel", "limite de", "disponivel para", "restante")) s -= 60
            if (containsAny(ctx, "valor", "total", "compra", "pix", "pagamento", "transferencia", "deposito", "saque", "fatura", "boleto", "recebeu", "enviou", "pagou")) s += 30
            if (containsAny(ctx, "parcela", "x de")) s -= 10 // valor da parcela, não o total
            return s
        }
        return candidates.maxWithOrNull(compareBy<AmountCandidate> { score(it) }.thenBy { -it.start })?.value
    }

    private fun parseMoney(raw: String): Double? {
        val cleaned = raw.trim()
        return try {
            when {
                cleaned.contains(",") -> cleaned.replace(".", "").replace(",", ".").toDouble()
                cleaned.matches(Regex("[0-9]+\\.[0-9]{2}")) -> cleaned.toDouble()
                else -> cleaned.replace(".", "").toDouble()
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun extractInstallments(original: String, norm: String): String? {
        val m = Pattern.compile(
            "(\\d{1,2})\\s*x\\s*(?:de\\s*)?(?:r\\$\\s*)?([0-9]{1,3}(?:\\.[0-9]{3})*,[0-9]{2}|[0-9]+,[0-9]{2})",
            Pattern.CASE_INSENSITIVE
        ).matcher(original)
        if (m.find()) return "${m.group(1)}x de R$ ${m.group(2)}"
        val p = Pattern.compile("parcela\\s*(\\d{1,2})\\s*(?:de|/)\\s*(\\d{1,2})", Pattern.CASE_INSENSITIVE)
            .matcher(original)
        if (p.find()) return "parcela ${p.group(1)}/${p.group(2)}"
        return null
    }

    private fun extractCardDigits(text: String): String? {
        val patterns = listOf(
            "(?:final|terminado em|termina em|cartao|cartão)\\D{0,12}?(\\d{4})\\b",
            "\\*{2,}\\s*(\\d{4})\\b",
            "•{2,}\\s*(\\d{4})\\b"
        )
        for (pattern in patterns) {
            val m = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(text)
            if (m.find()) return m.group(1)
        }
        return null
    }

    // ------------------------------------------------------------- contraparte

    private fun extractMerchant(
        title: String, text: String, norm: String, type: String?, bankName: String
    ): String {
        val full = "$title. $text"
        val patterns = listOf(
            // compra aprovada no iFood / compra de R$ x em Loja
            "aprovad[ao]\\s+(?:no|na|em|n[oa])\\s+(.+?)(?:\\s+no valor|\\s+de r\\$|\\.|,|\\s+as \\d|\\s+com o cartao|\\s+no cartao|\\s+para o cartao|\\s+no seu cartao|$)",
            "compra\\s+(?:de\\s+r\\$\\s*[0-9.,]+\\s+)?(?:aprovada\\s+)?(?:no|na|em)\\s+(.+?)(?:\\s+no valor|\\s+de r\\$|\\.|,|\\s+as \\d|\\s+com o cartao|\\s+no cartao|\\s+para o cartao|\\s+no seu cartao|$)",
            "voce comprou\\s+(?:no|na|em)\\s+(.+?)(?:\\.|,|$)",
            "estabelecimento[:\\s]+(.+?)(?:\\.|,|$)",
            "loja[:\\s]+(.+?)(?:\\.|,|$)",
            // pix / transferência: para X, de X
            "(?:pix|transferencia|ted|doc)\\s+(?:enviado|realizado|feito)?\\s*para\\s+(.+?)(?:\\s+no valor|\\s+de r\\$|\\.|,|\\s+em \\d|$)",
            "(?:enviou|pagou|transferiu)(?:\\s+um pix)?(?:\\s+de\\s+r\\$\\s*[0-9.,]+)?\\s+para\\s+(.+?)(?:\\.|,|$)",
            "(?:pix|transferencia|deposito|pagamento)\\s+(?:recebido|recebida)?\\s*de\\s+(.+?)(?:\\s+no valor|\\s+de r\\$|\\.|,|$)",
            "recebeu(?:\\s+um pix|\\s+uma transferencia)?(?:\\s+de\\s+r\\$\\s*[0-9.,]+)?\\s+de\\s+(.+?)(?:\\.|,|$)",
            "remetente[:\\s]+(.+?)(?:\\.|,|$)",
            "destinatario[:\\s]+(.+?)(?:\\.|,|$)",
            "favorecido[:\\s]+(.+?)(?:\\.|,|$)",
            "beneficiario[:\\s]+(.+?)(?:\\.|,|$)",
            // boleto / pagamento de conta
            "(?:boleto|conta|fatura)\\s+(?:de|da|do)\\s+(.+?)(?:\\s+no valor|\\s+de r\\$|\\.|,|\\s+vence|$)",
            "pagamento\\s+(?:de|para)\\s+(.+?)(?:\\s+no valor|\\s+de r\\$|\\.|,|$)",
            "cobranca\\s+(?:de|da|do)\\s+(.+?)(?:\\.|,|$)",
            // assinatura / recorrência
            "assinatura\\s+(?:de|da|do)?\\s*(.+?)(?:\\s+no valor|\\s+de r\\$|\\.|,|$)",
            // título: "Compra no iFood", "Pix para Maria"
            "^(?:compra|pix|pagamento)\\s+(?:no|na|em|para|de)\\s+(.+)$"
        )
        val normFull = normalize(full)
        for (pattern in patterns) {
            val m = Pattern.compile(pattern).matcher(normFull)
            if (m.find()) {
                val candidate = cleanMerchant(m.group(1) ?: "")
                if (candidate.length in 2..45 &&
                    !candidate.startsWith("r$") &&
                    candidate !in listOf("sua conta", "seu cartao", "voce", "sua fatura")
                ) return titleCase(candidate)
            }
        }
        // Título curto e útil, ex.: "iFood", "Netflix"
        val cleanTitle = title.trim()
        if (cleanTitle.length in 2..30 &&
            !containsAny(normalize(cleanTitle), "compra", "pix", "pagamento", "notificacao", "alerta", "fatura", "transferencia")
        ) return cleanTitle
        return ""
    }

    private fun cleanMerchant(raw: String): String = raw
        .replace(Regex("^(o|a|os|as|um|uma)\\s+"), "")
        .replace(Regex("\\s+(no|na|em|de|para|com|as|a)\\s*$"), "")
        .replace(Regex("[.*]+$"), "")
        .trim()

    private fun titleCase(text: String): String =
        text.split(" ").joinToString(" ") { word ->
            if (word.length <= 2) word
            else word.replaceFirstChar { it.titlecase(Locale("pt", "BR")) }
        }

    // --------------------------------------------------------------- categoria

    private fun inferCategory(
        merchant: String, norm: String, type: String?, isExpense: Boolean
    ): String {
        if (!isExpense) {
            return when {
                type != null && type.contains("Salário") -> "Salário"
                type != null && (type.contains("Rendimento") || type.contains("Cashback")) -> "Investimentos"
                type != null && type.contains("Estorno") -> "Outras Receitas"
                else -> "Outras Receitas"
            }
        }
        val search = normalize(merchant) + " " + norm
        fun has(vararg words: String) = words.any { search.contains(it) }
        return when {
            has("mercado livre", "mercadolivre", "amazon", "shopee", "shein", "aliexpress",
                "magalu", "magazine luiza", "casas bahia", "americanas") -> "Compras"
            has("ifood", "uber eats", "rappi", "mcdonald", "burger king", "subway", "habib",
                "outback", "restaurante", "lanchonete", "padaria", "cafe", "supermercado",
                "carrefour", "pao de acucar", "assai", "atacad", "acai", "hortifruti",
                "pizzaria", "mercado", "açougue", "acougue", "sorveteria") -> "Alimentação"
            has("uber", "99app", "99 ", "posto", "gasolina", "combustivel", "shell",
                "ipiranga", "pedagio", "estacionamento", "sem parar", "veloe", "onibus",
                "metro", "transporte", "cabify", "indriver") -> "Transporte"
            has("farmacia", "drogaria", "drogasil", "pague menos", "droga raia", "hospital",
                "clinica", "consulta", "laboratorio", "unimed", "dentista", "odonto",
                "plano de saude", "exame") -> "Saúde"
            has("enel", "copel", "sabesp", "cemig", "condominio", "aluguel", "claro", "vivo",
                "tim ", "oi fibra", "internet", "sanepar", "energia", "agua", "gas",
                "nio fibra", "fibra") -> "Moradia"
            has("netflix", "spotify", "cinema", "cinemark", "prime video", "disney", "hbo",
                "steam", "playstation", "xbox", "nintendo", "ingresso", "show", "teatro",
                "sympla", "eventim", "youtube premium", "deezer", "globoplay") -> "Lazer"
            has("amazon", "mercado livre", "mercadolivre", "shopee", "shein", "aliexpress",
                "magalu", "magazine luiza", "casas bahia", "americanas", "zara", "riachuelo",
                "renner", "centauro", "nike", "adidas", "netshoes", "loja") -> "Compras"
            has("udemy", "coursera", "alura", "faculdade", "universidade", "escola", "curso",
                "livraria", "colegio", "mensalidade escolar") -> "Educação"
            has("corretora", "nuinvest", "tesouro", "cdb", "cripto", "binance",
                "investimento") -> "Investimentos"
            type != null && type.contains("Tarifa") -> "Tarifas"
            type != null && type.contains("parcela de empréstimo", ignoreCase = true) -> "Empréstimos"
            type != null && type.contains("Saque") -> "Saque"
            type != null && type.contains("Recarga") -> "Recarga"
            else -> "Outros Gastos"
        }
    }
}
