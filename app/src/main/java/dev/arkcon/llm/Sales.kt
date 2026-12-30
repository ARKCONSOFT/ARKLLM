package dev.arkcon.llm

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/** Parse supported English sales notes before retrieval or generation. */
object Sales {
    val examples=linkedMapOf(
        "Quotation" to "Mr Ahmed 18mm marine plywood 50 sheets cost AED 85 per sheet add 15% markup and 5% VAT.",
        "Partial delivery" to "Mr Joseph ordered 150 sheets of 12mm MDF. Already delivered 85 sheets and another 25 sheets today.",
        "Payments" to "Mr Kareem total outstanding AED 12500 received AED 5000 yesterday and AED 2500 today.",
        "Invoices and returns" to "Mr Ali total invoices AED 25000 sales return AED 3500 payment received AED 10000.",
        "Revised price" to "Mr Hassan paid advance AED 7448 for 14 drums of Fevicol SH 50kg at old price AED 532 per drum. New price AED 570 per drum."
    )
    private const val AM="""(?:\d{1,3}(?:,\d{3})+|\d+)(?:\.\d{1,2})?"""
    private const val UNIT="""sheets?|drums?|pieces?|pcs?|bags?|rolls?|boxes|box|units?|tins?|bundles?|sets?|packs?|buckets?|nos"""
    private fun re(pattern:String)=Regex(pattern,RegexOption.IGNORE_CASE)
    private fun String.n()=replace(",","").toBigDecimal()
    private fun BigDecimal.money()="AED "+String.format(Locale.US,"%,.2f",setScale(2,RoundingMode.HALF_UP))
    private fun BigDecimal.qty()=stripTrailingZeros().toPlainString()
    private val zero=BigDecimal.ZERO
    private val salutation=re("""^(?:(?:hi|dear|hello) )?((?:mr|mrs|ms|dr)\.? [\p{L}'-]+)[,.: ]+""")
    private val costWord=re("""\bcosts?\b""")
    private val secret=re("""\b(?:mark[ -]?up|margin|profit|purchase cost|buying price|cost price|unit cost|costing)\b""")
    fun sensitive(q:String)=secret.containsMatchIn(q) || costWord.containsMatchIn(q)
    private val quotation=re("""\b(?:quot(?:e|ation)|selling price|sell at)\b""")
    private fun material(s:String):String {
        require(s.isNotBlank() && !sensitive(s) && !re("""\b(?:AED|vat|discount|price|rate|plus|add)\b|[%@]|\d+\s*(?:$UNIT)\b""").containsMatchIn(s))
        return s
    }
    private fun quote(s:String):String {
        val note=s.replace(re("""^(?:(?:please )?(?:quote(?: for)?|quotation for|for) )"""),"")
        val row=re("""^(.{1,95}?)\s+(\d[\d,]*)\s*($UNIT)\b[, ]+(?:(?:unit|purchase|buying) )?cost(?: price)?(?: is| of)?[: =]*(?:AED )?($AM)(?: AED)?(?: per ($UNIT)|/($UNIT))?[, .]+(?:add |with |\+ )?($AM)\s*%\s*mark[ -]?up[, ]+(?:and |plus |\+ )?(?:add )?($AM)\s*%\s*vat\b""").find(note) ?: error("quote")
        val (item,count,u,c,per,slash,m,t)=row.destructured
        fun same(a:String,b:String)=a.lowercase().removeSuffix("s")==b.lowercase().removeSuffix("s")
        require(listOf(per,slash).all {it.isEmpty() || same(it,u)})
        require(count.matches(Regex("""\d+|\d{1,3}(?:,\d{3})+""")))
        val tail=note.drop(row.value.length)
        require(!re("""[\d%]|\b(discount|excluding|freight|delivery|including|round|less|extra|transport)\b""").containsMatchIn(tail))
        require(c.n()>zero && t.n()<=BigDecimal(100))
        val x=Business.quote(count.n(),c.n(),m.n(),t.n())
        return "Please find our quotation below.\n\n"+material(item)+"\nQuantity: "+count+" "+u+
            "\nUnit price: "+x.unit.money()+"\nSubtotal: "+x.subtotal.money()+
            "\nVAT ("+t.n().qty()+"%): "+x.vat.money()+"\nGrand total: "+x.total.money()
    }
    private fun delivery(s:String):String {
        val row=re("""^(?:ordered|order(?:ed)? quantity[: ]+) *(\d+) ($UNIT) of (.{1,95}?)[., ]+(?:already |previously )?delivered (\d+)(?: ($UNIT))?(?: previously| earlier| yesterday)?[, .]+(?:and )?(?:another |delivered )?(\d+)(?: ($UNIT))? today\b""").find(s) ?: error("delivery")
        val (order,u,item,prior,u1,today,u2)=row.destructured
        require(listOf(u1,u2).all {it.isEmpty() || it.equals(u,true)})
        require(!re("""\d|\b(?:returned|damaged|cancelled)\b""").containsMatchIn(s.drop(row.value.length)))
        val (done,left)=Business.delivery(order.n(),prior.n(),today.n())
        return "We delivered "+today+" "+u+" of "+material(item)+" today. With the "+prior+" "+u+
            " delivered earlier, we have now delivered "+done.qty()+" of the "+order+" "+u+" ordered.\n\n"+
            if(left.signum()==0) "Your order is complete." else left.qty()+" "+u+" remain pending delivery."
    }
    private fun account(s:String):String {
        val opening=re("""^(?:original |total )?(?:outstanding(?: balance)?|invoices?(?: total)?)[: ]+(?:AED )?($AM)(?![\d,]|\.\d)""").find(s) ?: error("opening")
        val amount=opening.groupValues[1].n()
        val entry=re("""^(?:and )?(sales? returns?|returns?|payments? received|received(?: payment)?|paid|payment|another)?[: ]*(?:AED )?($AM)(?!\d|,\d|\.\d)(?: AED)?(?: (yesterday|today))?\b""")
        var rest=s.drop(opening.value.length).trimStart(' ','.',',',';')
        val payments=mutableListOf<String>()
        var paid=zero
        var returns=zero
        while(rest.isNotEmpty()){
            val m=entry.find(rest) ?: break
            val (label,value,day)=m.destructured
            if(label.contains("return",true)) returns+=value.n()
            else {
                require(label.isNotEmpty() && !label.equals("another",true) || payments.isNotEmpty())
                paid+=value.n()
                payments.add(value.n().money()+if(day.isBlank()) "" else " "+day.lowercase())
            }
            rest=rest.drop(m.value.length).trimStart(' ','.',',',';')
        }
        require(payments.isNotEmpty() || returns>zero)
        require(!re("""\d|\b(?:unpaid|discount|bounced|reversed|not received|pending cheque|credit note|tomorrow|last week)\b""").containsMatchIn(rest))
        val left=Business.outstanding(amount,paid,returns)
        val facts=mutableListOf<String>()
        if(payments.isNotEmpty()) facts.add("Thank you for your "+(if(payments.size==1) "payment" else "payments")+" of "+payments.joinToString(" and ")+".")
        if(returns>zero) facts.add("We have deducted "+returns.money()+" for sales returns.")
        if(payments.size>1) facts.add("Total received: "+paid.money()+".")
        return facts.joinToString(" ")+"\n\n"+when(left.signum()){
            1 -> "The remaining balance is "+left.money()+". Kindly arrange payment at your earliest convenience."
            0 -> "Your balance is settled in full."
            else -> "You have a credit of "+left.abs().money()+"."
        }
    }
    private fun advance(s:String):String {
        val row=re("""^(?:paid (?:an )?)?advance(?: payment)?(?: of)?[: ]+(?:AED )?($AM) for (\d+) ($UNIT) of (.{1,90}?) at (?:the )?(?:old|original) price(?: of)?[: ]+(?:AED )?($AM)(?: per (?:$UNIT))?[, .]+(?:the )?(?:new|revised) price(?: is| of)?[: ]+(?:AED )?($AM)(?: per (?:$UNIT))?(?!\d|,\d|\.\d)""").find(s) ?: error("advance")
        val (deposit,qty,u,item,old,price)=row.destructured
        require(re("""per ($UNIT)\b""").findAll(s).all {
            it.groupValues[1].lowercase().removeSuffix("s")==u.lowercase().removeSuffix("s")
        })
        val tail=s.drop(row.value.length)
        require(!tail.startsWith(" per ",true) && !tail.startsWith("/"))
        require(qty.n()>zero && deposit.n()>zero && old.n()*qty.n()==deposit.n())
        require(!re("""\b(?:vat|discount|delivered|paid|plus|AED|less|tax)\b|%""").containsMatchIn(tail))
        require(Regex("""\d+""").findAll(tail).all {it.value==qty})
        val x=Business.supply(deposit.n(),qty.n(),price.n())
        val info="Your advance of "+deposit.n().money()+" is for "+qty+" "+u+" of "+material(item)+". At the revised unit price of "+price.n().money()+", "
        val credit=if(x.credit>zero) " with "+x.credit.money()+" remaining as credit" else ""
        if(x.extra==zero) return info+"we can supply the full order"+credit+". No additional payment is required."
        return info+"your advance covers "+x.count.qty()+" full "+u+credit+".\n\nTo receive all "+qty+" "+u+
            ", please pay an additional "+x.extra.money()+". Please let us know which option you prefer."
    }
    // Exact, complete internal order questions are answered by decimal arithmetic,
    // not a generated quotation. Any unsupported wording still goes to the model.
    private val revisedOrderQuestion=re("""^I ordered (\d+) ($UNIT) at AED ($AM) each and received (\d+) ($UNIT)\. The remaining (\d+) ($UNIT) now cost AED ($AM) each\. My remaining advance is AED ($AM)\. How many full ($UNIT) can I receive, and how much extra must I pay to receive all (\d+)\?$""")
    // Validate all amounts and units before drafting a multi-part order answer.
    private val orderSummary=re("""^(?:a |the )?customer ordered (\d{1,9}) ($UNIT)(?: of [\p{L} -]{1,60})? at AED ($AM) per ($UNIT)[.,] (\d{1,9}) ($UNIT) (?:were |was )?delivered[.,] (?:the )?customer paid AED ($AM) in advance for the remaining ($UNIT)[.] (?:the )?supplier (?:increased|changed|revised) the price to AED ($AM) per ($UNIT)[.] (.+)$""")
    private fun prepaidSummary(text:String):String? {
        val match=orderSummary.matchEntire(text) ?: return null
        val g=match.groupValues
        val tasks=g[11]
        val unit=g[2].lowercase().removeSuffix("s")
        val clarify="Please confirm the pending quantity, unit, advance and revised unit price. No customer message was generated."
        if(!re("""^1[.)] how many [^?]*pending\? 2[.)] how many full [^?]*\? 3[.)] how much (?:advance|credit)[^?]*\? 4[.)] how much (?:additional|extra)[^?]*\? 5[.)] (?:draft|write|compose) .{0,60}whatsapp message .{0,100}(?:under|fewer than|less than) 40 words[.](?: check all calculations independently[.])?(?: do not make assumptions[.])?$""").matches(tasks) ||
            re("""\b(?:not delivered|discount|tax|vat|refund|fee|unpaid|cancelled|excluding|plus|minus|USD|INR)\b|%""").containsMatchIn(text) ||
            re("""\bAED\b""").containsMatchIn(tasks) ||
            Regex("""\d+""").findAll(tasks).map {it.value}.toList()!=listOf("1","2","3","4","5","40") ||
            listOf(4,6,8,10).any {g[it].lowercase().removeSuffix("s")!=unit} ||
            re("""\b($UNIT)\b""").findAll(tasks).any {it.value.lowercase().removeSuffix("s")!=unit}) return clarify
        val pending=g[1].n()-g[5].n()
        val deposit=g[7].n()
        val price=g[9].n()
        if(pending<=zero || price<=zero || deposit<=zero || (pending*g[3].n()).compareTo(deposit)!=0) return clarify
        if(re("""\bincreased\b""").containsMatchIn(text) && price<=g[3].n()) return clarify
        val x=Business.supply(deposit,pending,price)
        val message="Dear Customer, at "+price.money()+" per "+unit+", your advance covers "+x.count.qty()+
            " of "+pending.qty()+" pending "+g[2]+", with "+x.credit.money()+" in credit. "+
            (if(x.extra>zero) "Please pay "+x.extra.money()+" more for the full order." else "No additional payment is required.")
        return "1. Pending: "+pending.qty()+" "+g[2]+"\n2. Full units covered: "+x.count.qty()+
            "\n3. Remaining credit: "+x.credit.money()+"\n4. Additional payment: "+x.extra.money()+"\n5. "+message
    }
    fun calculate(request:String):String? {
        if(request.length<=1800 && request.contains("advance",true) && request.contains("WhatsApp",true))
            prepaidSummary(request.trim().replace(Regex("""\s+""")," "))?.let { return it }
        if(Drafting.scope(request)!="General") return null
        val text=request.trim().replace(Regex("""\s+""")," ")
        val m=revisedOrderQuestion.matchEntire(text)
        if(m!=null) {
            val (ordered,unit,old,received,receivedUnit,pending,pendingUnit,price,balance,askedUnit)=m.destructured
            val all=m.groupValues[11]
            fun same(a:String,b:String)=a.lowercase().removeSuffix("s")==b.lowercase().removeSuffix("s")
            if(!listOf(receivedUnit,pendingUnit,askedUnit).all {same(it,unit)} ||
                ordered.n()-received.n()!=pending.n() || pending.n()!=all.n() ||
                old.n()<=zero || price.n()<=zero || pending.n()<=zero) return null
            // The stated remaining advance is authoritative, even if it differs
            // from the original order value (e.g. prior payments or credits).
            val result=Business.supply(balance.n(),pending.n(),price.n())
            return "Full "+unit+": "+result.count.qty()+"\nRemaining credit: "+result.credit.money()+
                "\nTotal for all "+pending+" "+unit+": "+(pending.n()*price.n()).money()+
                "\nExtra payment required: "+result.extra.money()
        }
        val prefix=re("""^(?:please )?(?:calculate|compute|what is)\s+""").find(text) ?: return null
        val expression=text.drop(prefix.value.length).trimEnd('?', '=').trim()
        // Only mathematical characters plus at least one binary operator; do not
        // accidentally intercept dates, prose, or model/version numbers.
        if(!re("""^\d{4}-\d{1,2}-\d{1,2}$""").matches(expression) && re("""^[\d.,%()+*/×÷−\s-]{1,256}$""").matches(expression) &&
           expression.any {it in "+*/×÷−-"}) {
            return runCatching { Business.run(0,listOf(expression)) }.getOrNull()
        }
        return null
    }
    fun draft(request:String):String? {
        val text=request.removePrefix("Write a complete plain-text document in the requested language. Use readable headings and paragraphs. Request: ").trim().replace(Regex("""\s+""")," ")
            .replace(re("""^(?:/ec|ec mode|whatsapp)[: ,]+"""),"")
        val sal=salutation.find(text)
        val name=sal?.groupValues?.get(1).orEmpty()
        val s=text.drop(sal?.value?.length ?: 0)
        // Customer-facing calculators are opt-in: a named structured sales note,
        // explicit quotation request or actual drafting command. Price words alone
        // must never turn an ordinary question into a quotation.
        val channel=Drafting.scope(request)
        val explicitQuote=re("""^(?:(?:please|customer)\s+)*(?:(?:create|prepare|make|generate|draft|send|give)\s+(?:a\s+)?(?:customer\s+)?)?(?:quote|quotation)\b""").containsMatchIn(text)
        if(channel=="General" && !explicitQuote &&
            (sal==null || re("""\b(?:how (?:many|much)|what (?:is|are)|can you calculate|calculate)\b""").containsMatchIn(s))) return null
        fun has(pattern:String)=re(pattern).containsMatchIn(s)
        val kind=when {
            has("""\badvance\b""") && has("""\b(?:new|revised|old) price\b""") -> "Prepaid order"
            has("""\b(?:outstanding|invoices?)\b""") && has("""\b(?:received|paid|sales? returns?|payment AED)\b""") && has("""\d""") -> "Statement of account"
            has("""\border(?:ed)?\b""") && has("""\bdelivered\b""") && has("""\d""") -> "Partial delivery"
            (explicitQuote || quotation.containsMatchIn(s) || secret.containsMatchIn(s) || sal!=null) && sensitive(s) && (has("""\d""") || quotation.containsMatchIn(s) || has("""\b(?:EC mode|customer|WhatsApp)\b""")) -> "Quotation"
            else -> return null
        }
        return try {
            require(!has("""\b(?:USD|INR|EUR|excluding tax|not yet|cancelled|not paid|not delivered|not received|unconfirmed|do not deduct|excluding delivery)\b"""))
            val body=when(kind){
                "Quotation" -> quote(s)
                "Partial delivery" -> delivery(s)
                "Prepaid order" -> advance(s)
                else -> account(s)
            }
            val email=Drafting.scope(request)=="Email"
            val heading=if(email) "Subject: "+kind+"\n\n" else ""
            val greeting=if(name.isEmpty()) "Hello," else (if(email) "Dear " else "Hi ")+name+","
            heading+greeting+"\n\n"+body+"\n\nThank you."
        } catch(e:IllegalArgumentException){help(kind)} catch(e:IllegalStateException){help(kind)}
    }
    private fun help(kind:String)="Please check the figures in ☰ → Tools, memory & PDFs → Work tools & memory → "+kind+". "+when(kind) {
        "Quotation" -> "Enter one material, quantity, unit cost, markup % and VAT %. No customer quote has been generated."
        "Partial delivery" -> "Separate the order quantity, previous deliveries and today’s delivery."
        "Prepaid order" -> "Check the advance against the original quantity and price, then confirm the revised price."
        else -> "Separate the original balance, payments received and sales returns."
    }
}
