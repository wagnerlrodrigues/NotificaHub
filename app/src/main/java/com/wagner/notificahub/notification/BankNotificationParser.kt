package com.wagner.notificahub.notification

import java.util.Locale
import java.util.regex.Pattern

data class ParsedBankTransaction(
    val bankName: String,
    val amount: Double,
    val merchant: String,
    val category: String,
    val paymentMethod: String,
    val cardLastDigits: String? = null,
    val isExpense: Boolean = true,
    val confidence: Float = 1.0f
)

object BankNotificationParser {

    private val BANK_PACKAGE_MAP = mapOf(
        "com.nu.production" to "Nubank",
        "br.com.nubank" to "Nubank",
        "com.itau" to "Itaú",
        "com.itau.personnalite" to "Itaú Personnalité",
        "com.itau.cartoes" to "Itaú Cartões",
        "com.itau.iti" to "Iti Itaú",
        "com.bradesco" to "Bradesco",
        "com.bradesco.cartoes" to "Bradesco Cartões",
        "com.bradesco.next" to "Next",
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
        "com.wise" to "Wise"
    )

    fun guessBankNameFromPackage(packageName: String): String {
        return BANK_PACKAGE_MAP[packageName] ?: detectBankFromPackageName(packageName) ?: "Banco / Carteira"
    }

    private fun detectBankFromPackageName(packageName: String): String? {
        val lower = packageName.lowercase(Locale.ROOT)
        return when {
            lower.contains("nubank") -> "Nubank"
            lower.contains("itau") -> "Itaú"
            lower.contains("bradesco") -> "Bradesco"
            lower.contains("santander") -> "Santander"
            lower.contains("inter") -> "Banco Inter"
            lower.contains("c6bank") || lower.contains("c6") -> "C6 Bank"
            lower.contains("caixa") -> "Caixa"
            lower.contains("picpay") -> "PicPay"
            lower.contains("mercadopago") -> "Mercado Pago"
            lower.contains("pagseguro") || lower.contains("pagbank") -> "PagBank"
            lower.contains("neon") -> "Neon"
            lower.contains("willbank") -> "Will Bank"
            lower.contains("pan") -> "Banco Pan"
            lower.contains("sicoob") -> "Sicoob"
            lower.contains("sicredi") -> "Sicredi"
            else -> null
        }
    }

    fun isFinancialApp(packageName: String, title: String, text: String): Boolean {
        if (BANK_PACKAGE_MAP.containsKey(packageName)) return true
        if (detectBankFromPackageName(packageName) != null) return true

        val combined = "$title $text".lowercase(Locale("pt", "BR"))
        val financialKeywords = listOf(
            "r$", "brl", "compra", "aprovada", "aprovado", "pix", "transferência",
            "transferencia", "pagamento", "cartão", "cartao", "fatura", "débito", "debito",
            "crédito", "credito", "gasto", "gastou", "transação", "transacao", "enviou",
            "recebeu", "depósito", "deposito", "saldo", "saque", "boleto", "recarga"
        )
        return financialKeywords.any { combined.contains(it) }
    }

    fun parse(packageName: String, title: String, text: String): ParsedBankTransaction? {
        return try {
            val bankName = BANK_PACKAGE_MAP[packageName]
                ?: detectBankFromPackageName(packageName)
                ?: detectBankFromText(title, text)
                ?: "Banco / Carteira"
            val combined = "$title - $text"

            val amount = extractAmount(combined) ?: return null
            val (merchant, category) = extractMerchantAndCategory(title, text, bankName)
            val paymentMethod = detectPaymentMethod(combined)
            val cardDigits = extractCardDigits(combined)
            val isExpense = !combined.contains("recebeu um pix", ignoreCase = true) &&
                    !combined.contains("transferência recebida", ignoreCase = true) &&
                    !combined.contains("transferencia recebida", ignoreCase = true) &&
                    !combined.contains("depósito recebido", ignoreCase = true) &&
                    !combined.contains("deposito recebido", ignoreCase = true) &&
                    !combined.contains("pix recebido", ignoreCase = true)

            ParsedBankTransaction(
                bankName = bankName,
                amount = amount,
                merchant = merchant.ifBlank { "Transação em $bankName" },
                category = category,
                paymentMethod = paymentMethod,
                cardLastDigits = cardDigits,
                isExpense = isExpense
            )
        } catch (e: Throwable) {
            null
        }
    }

    private fun detectBankFromText(title: String, text: String): String? {
        val combined = "$title $text".lowercase(Locale("pt", "BR"))
        return when {
            combined.contains("nubank") || combined.contains("nu pagamentos") -> "Nubank"
            combined.contains("itau") || combined.contains("itaú") -> "Itaú"
            combined.contains("bradesco") -> "Bradesco"
            combined.contains("santander") -> "Santander"
            combined.contains("banco do brasil") || combined.contains("ourocard") || combined.contains("bb:") -> "Banco do Brasil"
            combined.contains("inter") || combined.contains("banco inter") -> "Banco Inter"
            combined.contains("c6") || combined.contains("c6 bank") -> "C6 Bank"
            combined.contains("caixa") -> "Caixa"
            combined.contains("picpay") -> "PicPay"
            combined.contains("mercado pago") -> "Mercado Pago"
            combined.contains("pagbank") -> "PagBank"
            combined.contains("neon") -> "Neon"
            combined.contains("btg") -> "BTG Pactual"
            else -> null
        }
    }

    private fun extractAmount(text: String): Double? {
        // Look for formats like: R$ 45,90 or R$ 1.250,00 or R$45.90 or 45,90
        val regex = Pattern.compile("(?:R\\$\\s*|BRL\\s*|valor\\s*(?:de)?\\s*R?\\$?\\s*)([0-9]{1,3}(?:\\.[0-9]{3})*,[0-9]{2}|[0-9]+,[0-9]{2}|[0-9]+(?:\\.[0-9]{2}))")
        val matcher = regex.matcher(text)
        if (matcher.find()) {
            val raw = matcher.group(1) ?: return null
            val normalized = raw.replace(".", "").replace(",", ".")
            return normalized.toDoubleOrNull()
        }

        // Fallback: search for standard number with comma
        val fallbackRegex = Pattern.compile("([0-9]{1,3}(?:\\.[0-9]{3})*,[0-9]{2})")
        val fallbackMatcher = fallbackRegex.matcher(text)
        if (fallbackMatcher.find()) {
            val raw = fallbackMatcher.group(1) ?: return null
            val normalized = raw.replace(".", "").replace(",", ".")
            return normalized.toDoubleOrNull()
        }
        return null
    }

    private fun extractCardDigits(text: String): String? {
        val regex = Pattern.compile("(?:final|terminado em|cartão)\\s*(?:com final)?\\s*(\\d{4})", Pattern.CASE_INSENSITIVE)
        val matcher = regex.matcher(text)
        if (matcher.find()) {
            return matcher.group(1)
        }
        return null
    }

    private fun detectPaymentMethod(text: String): String {
        val lower = text.lowercase(Locale("pt", "BR"))
        return when {
            lower.contains("crédito") || lower.contains("credito") -> "Cartão de Crédito"
            lower.contains("débito") || lower.contains("debito") -> "Cartão de Débito"
            lower.contains("pix") -> "PIX"
            lower.contains("boleto") -> "Boleto"
            lower.contains("cartão") || lower.contains("cartao") -> "Cartão de Crédito"
            else -> "Cartão de Crédito"
        }
    }

    private fun extractMerchantAndCategory(title: String, text: String, bankName: String): Pair<String, String> {
        val combined = "$title $text"
        val lower = combined.lowercase(Locale("pt", "BR"))

        // Extract merchant name
        var merchant = ""

        // Patterns:
        // "Compra de R$ 50 aprovada no(a) [Merchant] em..."
        // "Compra aprovada em [Merchant] no valor..."
        // "Você pagou R$ 50 para [Merchant]..."
        // "Pix enviado para [Merchant]..."
        val patterns = listOf(
            Pattern.compile("aprovada no(?:\\(a\\))?\\s+(.*?)(?:\\s+no valor|\\s+de R\\$|\\.|,|\\s+às|\\s+em\\s+\\d)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("compra (?:de R\\$\\s*[0-9.,]+\\s+)?(?:aprovada\\s+)?em\\s+(.*?)(?:\\s+no valor|\\s+de R\\$|\\.|,|\\s+às|\\s+com o cartão)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(?:você pagou|pagamento de|enviou um pix para|pix enviado para)\\s+(.*?)(?:\\s+no valor|\\s+de R\\$|\\.|,)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("no estabelecimento\\s+(.*?)(?:\\.|,|$)", Pattern.CASE_INSENSITIVE)
        )

        for (pattern in patterns) {
            val m = pattern.matcher(text)
            if (m.find()) {
                val candidate = m.group(1)?.trim()?.replace(Regex("^(o|a|os|as)\\s+"), "")
                if (!candidate.isNullOrBlank() && candidate.length in 2..40 && !candidate.startsWith("R$")) {
                    merchant = candidate
                    break
                }
            }
        }

        if (merchant.isBlank()) {
            // Check if title has something useful like "Compra no Ifood"
            val titlePattern = Pattern.compile("(?:compra no|compra na|compra em|pix para)\\s+(.*)", Pattern.CASE_INSENSITIVE)
            val tm = titlePattern.matcher(title)
            if (tm.find()) {
                merchant = tm.group(1)?.trim() ?: ""
            }
        }

        if (merchant.isBlank()) {
            merchant = "Compra $bankName"
        }

        // Smart Category inference
        val category = inferCategory(merchant, lower)

        return Pair(cleanMerchantName(merchant), category)
    }

    private fun inferCategory(merchant: String, fullText: String): String {
        val search = "$merchant $fullText".lowercase(Locale("pt", "BR"))

        return when {
            search.contains("ifood") || search.contains("uber eats") || search.contains("rappi") ||
                    search.contains("mcdonald") || search.contains("burger king") || search.contains("bk") ||
                    search.contains("subway") || search.contains("habib") || search.contains("outback") ||
                    search.contains("restaurante") || search.contains("lanchonete") || search.contains("padaria") ||
                    search.contains("bar ") || search.contains("cafe") || search.contains("café") ||
                    search.contains("mercado") || search.contains("supermercado") || search.contains("carrefour") ||
                    search.contains("pao de acucar") || search.contains("pão de açúcar") || search.contains("assai") ||
                    search.contains("atacad") || search.contains("acai") || search.contains("açai") ||
                    search.contains("hortifruti") || search.contains("sorvete") || search.contains("churrascaria") ||
                    search.contains("pizzaria") -> "Alimentação"

            search.contains("uber") || search.contains("99") || search.contains("99app") ||
                    search.contains("posto") || search.contains("gasolina") || search.contains("combustivel") ||
                    search.contains("combustível") || search.contains("shell") || search.contains("ipiranga") ||
                    search.contains("br distribuidora") || search.contains("abastece") || search.contains("pedagio") ||
                    search.contains("pedágio") || search.contains("estacionamento") || search.contains("sem parar") ||
                    search.contains("veloe") || search.contains("onibus") || search.contains("metrô") -> "Transporte"

            search.contains("farmacia") || search.contains("farmácia") || search.contains("drogaria") ||
                    search.contains("drogasil") || search.contains("pague menos") || search.contains("raia") ||
                    search.contains("droga raia") || search.contains("sao paulo") || search.contains("hospital") ||
                    search.contains("clinica") || search.contains("clínica") || search.contains("consulta") ||
                    search.contains("laboratorio") || search.contains("unimed") || search.contains("dentista") -> "Saúde"

            search.contains("enel") || search.contains("copel") || search.contains("sabesp") ||
                    search.contains("light") || search.contains("cemig") || search.contains("eletropaulo") ||
                    search.contains("condominio") || search.contains("condomínio") || search.contains("aluguel") ||
                    search.contains("claro") || search.contains("vivo") || search.contains("tim") ||
                    search.contains("oi fibra") || search.contains("internet") || search.contains("gas") ||
                    search.contains("gás") || search.contains("sanepar") -> "Moradia"

            search.contains("netflix") || search.contains("spotify") || search.contains("cinema") ||
                    search.contains("cinemark") || search.contains("cinepolis") || search.contains("prime video") ||
                    search.contains("disney") || search.contains("hbo") || search.contains("max") ||
                    search.contains("steam") || search.contains("playstation") || search.contains("psn") ||
                    search.contains("xbox") || search.contains("nintendo") || search.contains("ingresso") ||
                    search.contains("show") || search.contains("teatro") || search.contains("sympla") ||
                    search.contains("eventim") -> "Lazer"

            search.contains("amazon") || search.contains("mercado livre") || search.contains("mercadolivre") ||
                    search.contains("shopee") || search.contains("shein") || search.contains("aliexpress") ||
                    search.contains("magalu") || search.contains("magazine luiza") || search.contains("casas bahia") ||
                    search.contains("americanas") || search.contains("zara") || search.contains("riachuelo") ||
                    search.contains("renner") || search.contains("c&a") || search.contains("centauro") ||
                    search.contains("nike") || search.contains("adidas") || search.contains("netshoes") ||
                    search.contains("loja") || search.contains("calcados") || search.contains("vestuario") -> "Compras"

            search.contains("udemy") || search.contains("coursera") || search.contains("alura") ||
                    search.contains("faculdade") || search.contains("universidade") || search.contains("escola") ||
                    search.contains("curso") || search.contains("livraria") || search.contains("saraiva") ||
                    search.contains("leitura") || search.contains("cultura") || search.contains("colegio") -> "Educação"

            search.contains("corretora") || search.contains("nuinvest") || search.contains("rico") ||
                    search.contains("xp") || search.contains("clear") || search.contains("tesouro") ||
                    search.contains("cdb") || search.contains("ações") || search.contains("cripto") ||
                    search.contains("binance") -> "Investimentos"

            else -> "Outros Gastos"
        }
    }

    private fun cleanMerchantName(merchant: String): String {
        return merchant
            .replace(Regex("(?i)pagamento para\\s+"), "")
            .replace(Regex("(?i)compra no\\s+"), "")
            .replace(Regex("(?i)compra em\\s+"), "")
            .replace(Regex("(?i)transferência para\\s+"), "")
            .trim()
            .split(" ")
            .joinToString(" ") { word ->
                word.lowercase(Locale("pt", "BR"))
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pt", "BR")) else it.toString() }
            }
    }
}
