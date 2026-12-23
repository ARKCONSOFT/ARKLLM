package dev.arkcon.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

private fun BigDecimal.plain()=stripTrailingZeros().toPlainString()
private fun BigDecimal.cash()=setScale(2,RoundingMode.HALF_UP).toPlainString()
private fun BigDecimal.over(b:BigDecimal):BigDecimal {
    require(b.signum()!=0) {"Cannot divide by zero."}
    return divide(b,MathContext.DECIMAL128)
}
private fun number(s:String):BigDecimal {
    val clean=s.trim()
    require(clean.matches(Regex("""(?:\d+|\d{1,3}(?:,\d{3})+)(?:\.\d+)?""")) && clean.length<=40) {"Enter a positive amount or zero. Use a decimal point."}
    return clean.replace(",","").toBigDecimal()
}
private class Expression(raw:String) {
    private val s=raw.replace('×','*').replace('÷','/').replace('−','-')
    private var i=0
    private fun take(c:Char):Boolean {
        while(i<s.length && s[i].isWhitespace()) i++
        if(s.getOrNull(i)!=c) return false
        i++
        return true
    }
    private fun atom():BigDecimal {
        val neg=take('-')
        val value=if(take('(')) {
            val n=sum()
            require(take(')')) {"Missing closing bracket."}
            n
        } else {
            val start=i
            while(i<s.length && s[i] in "0123456789.,") i++
            number(s.substring(start,i))
        }
        val signed=if(neg) -value else value
        return if(take('%')) signed.movePointLeft(2) else signed
    }
    private fun product():BigDecimal {
        var n=atom()
        while(true) when {
            take('*')->n=n*atom()
            take('/')->n=n.over(atom())
            else->return n
        }
    }
    private fun sum():BigDecimal {
        var n=product()
        while(true) when {
            take('+')->n=n+product()
            take('-')->n=n-product()
            else->return n
        }
    }
    fun result():String {
        require(s.length<=256 && s.count {it=='('}<=32) {"Shorten the expression."}
        val n=sum()
        require(i==s.length) {"Check the expression near character "+(i+1)}
        return n.plain()
    }
}
data class WorkForm(val name:String,val labels:List<String>,val defaults:List<String> = emptyList())
object Business {
    val forms=listOf(
        WorkForm("Calculator",listOf("Expression • + − × ÷ ( ) • 5% means 0.05")),
        WorkForm("Remove VAT",listOf("Amount including VAT","VAT %"),listOf("","5")),
        WorkForm("Add VAT",listOf("Amount before VAT","VAT %"),listOf("","5")),
        WorkForm("Commission",listOf("Cleared amount including VAT","VAT %","Commission % on net"),listOf("","5","5")),
        WorkForm("Quotation",listOf("Material","Quantity","Unit cost excluding VAT","Markup % on cost","VAT %"),listOf("","","","15","5")),
        WorkForm("Statement of account",listOf("Invoices • one amount per line","Payments • one per line","Sales returns • one per line"),listOf("","0","0")),
        WorkForm("Prepaid order",listOf("Quantity prepaid","Original unit price","Quantity delivered at original price","New unit price")),
        WorkForm("Material list",listOf("One per line • e.g. UPVC glue 500ml 3 tins")),
        WorkForm("Memory & rules",listOf("Your profile","Instructions for Gemma"))
    )
    fun run(tool:Int,fields:List<String>):String {
        fun n(i:Int)=number(fields[i])
        fun total(i:Int)=fields[i].lineSequence().filter {it.isNotBlank()}.map {number(it)}.reduceOrNull(BigDecimal::add) ?: error("Enter an amount or 0.")
        return when(tool) {
            0->Expression(fields[0]).result()
            1,2,3->{
                val rate=n(1).movePointLeft(2)
                val factor=BigDecimal.ONE+rate
                val gross=if(tool==2) n(0)*factor else n(0)
                val net=if(tool==2) n(0) else gross.over(factor)
                val vat=if(tool==2) n(0)*rate else (gross*rate).over(factor)
                fun show(x:BigDecimal)=if(tool==3) x.plain() else x.cash()
                "Including VAT: AED "+show(gross)+"\nExcluding VAT: AED "+show(net)+"\nVAT ("+n(1).plain()+"%): AED "+show(vat)+
                    if(tool==3) "\nCommission ("+n(2).plain()+"%): AED "+(gross*n(2).movePointLeft(2)).over(factor).plain() else ""
            }
            4->{
                val qty=n(1)
                require(qty.signum()>0 && fields[0].isNotBlank()) {"Enter a material and quantity above zero."}
                val unit=n(2)*(BigDecimal.ONE+n(3).movePointLeft(2))
                val subtotal=qty*unit
                val vat=subtotal*n(4).movePointLeft(2)
                fields[0].trim()+"\nQuantity: "+qty.plain()+"\nUnit before VAT: AED "+unit.plain()+
                    "\nSubtotal: AED "+subtotal.cash()+"\nVAT ("+n(4).plain()+"%): AED "+vat.cash()+
                    "\nTotal: AED "+(subtotal+vat).cash()+"\n\nInternal gross profit: AED "+(subtotal-qty*n(2)).cash()
            }
            5->{
                val a=total(0);val b=total(1);val c=total(2)
                "Invoices: AED "+a.cash()+"\nPayments: AED "+b.cash()+"\nSales returns: AED "+c.cash()+"\nOutstanding: AED "+(a-b-c).cash()
            }
            6->{
                val remaining=n(0)-n(2)
                require(listOf(n(0),n(2)).all {it.stripTrailingZeros().scale()<=0} && remaining.signum()>=0 && n(3).signum()>0) {"Check whole quantities, delivery and new price."}
                val balance=remaining*n(1)
                val count=balance.divideToIntegralValue(n(3)).min(remaining)
                "Available: AED "+balance.cash()+"\nComplete units: "+count.plain()+"\nCredit left: AED "+(balance-count*n(3)).cash()+
                    "\nExtra to supply all pending units: AED "+(remaining*n(3)-balance).max(BigDecimal.ZERO).cash()
            }
            7->materials(fields[0])
            else->error("Choose a tool.")
        }
    }
    private val row=Regex("""^(.+?)\s+(?:[-:]\s*)?(\d+(?:\.\d+)?)\s*(pcs?|pieces?|nos?|'nos|no's|boxes|box|tins?|rolls?|drums?|bags?|sheets?|bundles?|buckets?|sets?|units?|pairs?|packs?)$""",RegexOption.IGNORE_CASE)
    private fun materials(raw:String):String {
        val sums=linkedMapOf<Pair<String,String>,BigDecimal>()
        val names=mutableMapOf<String,String>()
        val missing=mutableListOf<String>()
        raw.lineSequence().map {it.trim().replace(Regex("""\s+""")," ")}.filter {it.isNotBlank()}.forEach {line->
            val match=row.matchEntire(line)
            if(match==null) missing.add(line+" | Not specified | Not specified")
            else {
                val (name,qty,u)=match.destructured
                val unit=when(val v=u.lowercase()) {
                    "pc","piece","pieces"->"pcs"
                    "no","no's"->"nos"
                    "box"->"boxes"
                    else->if(v.endsWith("s")) v else v+"s"
                }
                val id=name.lowercase()
                names.putIfAbsent(id,name)
                val key=id to unit
                sums[key]=(sums[key]?:BigDecimal.ZERO)+number(qty)
            }
        }
        require(sums.isNotEmpty() || missing.isNotEmpty()) {"Paste a material list."}
        return (listOf("Material | Quantity | Unit")+sums.map {(k,v)->names.getValue(k.first)+" | "+v.plain()+" | "+k.second}+missing).joinToString("\n")
    }
}
