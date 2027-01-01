package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.FoodItem

/**
 * Finds foods a person must not get, from what they typed under allergies, intolerances and foods to avoid (pure
 * Kotlin, unit tested). Dish names rarely name the ingredient ("gulab jamun" is milk, "samosa" is wheat), so each
 * common allergen has the Indian and western dishes that normally contain it. When a dish is usually, but not always,
 * made with the allergen it counts as containing it: leaving out a safe dish costs little, showing an unsafe one may not.
 *
 * It's a filter on names, not a guarantee. The pages that use it keep telling people to check ingredients.
 */
object Allergens {
    /** A food name split into lower-case words, without a plural "s", framed by spaces so whole words can be searched. */
    private fun norm(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }
        .joinToString(" ", " ", " ") { if (it.length > 3 && it.endsWith("s") && !it.endsWith("ss")) it.dropLast(1) else it }

    private class Group(val typed: Regex, words: String, exceptions: String = "", val flag: (FoodItem) -> Boolean? = { null }) {
        private val words = words.split(',').map { norm(it) }.filter { it.isNotBlank() }
        private val exceptions = exceptions.split(',').map { norm(it) }.filter { it.isNotBlank() }
        /** [name] is already normalised. Exceptions ("coconut milk") are taken out of the name before looking. */
        fun inFood(f: FoodItem, name: String): Boolean {
            flag(f)?.let { return it }
            val n = exceptions.fold(name) { s, e -> s.replace(e, " ") }
            return words.any { it in n }
        }
    }

    /** Foods of the built-in list carry checked diet marks. Library, online, AI and own foods may have them wrong. */
    private fun marksChecked(f: FoodItem) = !f.isCustom && f.barcode == null &&
        listOf("INDB", "USDA FDC Foundation", "USDA FDC SR", "USDA FNDDS", "Open Food Facts", "User", "AI").none { f.source.startsWith(it, ignoreCase = true) }

    private val groups = listOf(
        Group(
            Regex("dairy|lactose|casein|whey|\\bmilks?\\b|dood?h"),
            "milk,doodh,dudh,paneer,panir,chenna,chhena,curd,dahi,doi,yogurt,yoghurt,skyr,kefir,cheese,cheesy,cheesecake,feta,mozzarella,cheddar,parmesan,ricotta,butter,buttery,makhan,makhani,makhanwala,maska," +
                "ghee,lassi,chaas,chaa,buttermilk,raita,pachadi,whey,casein,cream,creamy,malai,malaidar,rabri,rabdi,khoya,mawa,mithai,kheer,phirni,firni,payasam,payesh,basundi,dudhpak,doodhpak,shrikhand,amrakhand,rasgulla,rasmalai,rajbhog,cham cham," +
                "gulab jamun,jamun gulab,kala jamun,sandesh,peda,penda,barfi,burfi,kalakand,ladoo,laddu,halwa,halwo,sheera,sheero,shiro,mohanthal,mohan thal,mysore pak,soan papdi,son papdi,ghevar,malpua,katli,puran poli,ice cream,kulfi,falooda,custard,pudding,tiramisu," +
                "kadhi,mor kuzhambu,majjiga,majjige,korma,kurma,kofta,lababdar,pasanda,shahi,reshmi,rezala,stroganoff,tikka,tandoori,chaap,biryani,naan,kulcha,bhatura,bhature,white sauce,pink sauce,alfredo,lasagna,lasagne,pizza,calzone,quesadilla,risotto,pesto," +
                "burger,cake,pastry,muffin,cupcake,brownie,cookie,biscuit,donut,doughnut,croissant,puff,rusk,pancake,waffle,macaron,chocolate,choco,milkshake,shake,latte,cappuccino,mocha,frappe,frappé,chai,thandai,horlick,bournvita,toffee,caramel,mayo,ranch,tzatziki,mass gainer,protein bar,oreo,5 star,snicker,gem,changezi,rogan josh,saagwala,galouti,shawarma,caesar,cobb,kabab,kebab,seekh,afghani,handi,french toast,bombay toast,banana bread,sandwich,hot dog,taco,burrito,bolognese,thali,pulao,kosha,yakhni,laal maas,nihari,al faham,pav,fried chicken,wrap,frankie,kathi",
            "peanut butter,almond butter,nut butter,cocoa butter,coconut milk,almond milk,soy milk,soya milk,oat milk,rice milk,cashew milk,coconut cream,coconut yogurt,no milk,no butter,no ghee,without ghee,without milk,milk free,dairy free,rice cake,puffed rice cake,black tea,falooda seed,ice cream bean,butter bean,cream of tartar,cream of wheat,cream of rice,dark chocolate,butternut,lemon tea,green tea,pongal ladoo",
            flag = { f -> if (f.isVegan) false else if (marksChecked(f) && f.isVegetarian && !f.containsEgg) true else null },
        ),
        Group(
            Regex("gluten|wheat|celiac|coeliac|maida|\\batta\\b"),
            "wheat,gehu,atta,maida,flour tortilla,tortilla,flour,roti,rotli,chapati,chapatti,phulka,poli,bhakri,bhakhri,paratha,parotta,parota,naan,kulcha,bhatura,bhature,puri,poori,luchi,radhaballavi,kachori,kochuri,samosa,pav,bun,bread,toast,sandwich,burger,pizza,calzone,bruschetta,crouton," +
                "pasta,noodle,maggi,yippee,ramen,macaroni,mac and cheese,spaghetti,penne,lasagna,lasagne,aglio,chow mein,chowmein,chopsuey,thukpa,pad thai,vermicelli,semiya,sevai,seviyan,sevaiyan,lapsi,falooda,upma,rava,rawa,sooji,suji,semolina,sheera,sheero,shiro,kesari,dalia,fada,thuli,couscous,bulgur,seitan," +
                "barley,jau,rye,malt,beer,biscuit,cookie,cracker,rusk,cake,pastry,muffin,cupcake,brownie,donut,doughnut,croissant,puff,khari,nankhatai,pancake,waffle,cheesecake,tiramisu,macaron,cream roll,cone,kitkat,wafer bar,cereal,muesli,granola,oat,chocos," +
                "khakhra,thepla,dhebra,dhokli,muthia,muthiya,mathri,namak para,shakarpara,shakkarpara,shakkar para,farsi,ghughra,gujiya,ghevar,malpua,jalebi,balushahi,gulab jamun,kala jamun,churma,baati,bati,litti,siddu,thekua,pinni,sukhdi,gol papdi,sutarfeni,soan papdi,son papdi,halwasan,prasad,pak,pakwan,puran poli," +
                "momo,dim sum,bao,wonton,spring roll,frankie,kathi roll,roll,wrap,shawarma,burrito,quesadilla,pita,bagel,hot dog,nugget,cutlet,zinger,manchurian,falafel plate,mezze,fish finger,fried chicken,soy sauce,schezwan,hakka,pani puri,bhel,sev puri,papdi chaat,sev khamani,bonda,bun maska,thali,wheatgrass,bournvita,horlick,rasabali,cham cham,achappam,diwali nasta,bhakharvadi,tokri chaat,haleem,nihari,khara bath,khara bhath,bisi rava,kulche,thalipeeth,popcorn chicken,chicken popcorn,koliwada,teriyaki,tempura,chilli paneer,paneer chilli,chilli chicken,honey chilli,chilli potato,dragon chicken,lollipop,manchow,hot and sour,indo chinese,chicken 65,taco,alupuri,cornflake,corn flake,fryum,far far,sausage,modak fried,ghari,dabeli,fish chop,egg chop,dimer chop,vegetable chop,pazham pori,tempeh,miso,rassa pav,oreo,digestive,nutrichoice,5 star,snicker,dairy milk chocolate,gem,kurkure,multigrain,fish and chip,onion ring,caesar,cauliflower 65,gobi 65,kimchi,sushi,bibimbap,korean,hing,asafoetida,barbecue sauce,bbq",
            "gluten free,jowar roti bhakri,bajra roti rotla,jolada rotti karnataka jowar roti,bhakri jowar,pithla bhakri,nachni ragi roti,corn tortilla,rice noodle,rice vermicelli,rice sevai,lemon sevai,rice cake,puffed rice cake,corn flour,rice flour,besan flour,gram flour,ragi flour,bajra flour,jowar flour,nachni flour,buckwheat flour,buckwheat,water chestnut flour,jowar bhakri,jowar roti,bajra roti,bajre ki roti,bajra rotla,makki di roti,makki ki roti,makai roti,ragi roti,nachni ragi roti,akki rotti,rice roti,rajgira roti,kuttu roti,singhare ki puri,rajgira puri,singhare ka halwa,rajgira sheera,kopra pak,sing pak,gund pak,sushi roll,california roll,potato wafer,banana wafer",
        ),
        Group(
            Regex("\\bnuts?\\b|peanut|groundnut|almond|cashew|walnut|pistachio|hazelnut|badam|kaju|\\bsing\\b|moongfali|mungfali"),
            "nut,almond,badam,walnut,akhrot,cashew,kaju,pistachio,pista,hazelnut,pecan,macadamia,pine nut,chilgoza,marzipan,praline,macaron,peanut,groundnut,moongfali,sing,shing,shengdana,chikki,satay,dry fruit,dryfruit,trail mix,muesli,granola,smoothie bowl,nutella,snicker," +
                "shahi,korma,kurma,navratan,pasanda,lababdar,thandai,kahwa,katli,laddu,ladoo,halwa,barfi,burfi,kulfi,basundi,rabri,ghari,pak,adadiya,pinni,pesto,pad thai,dabeli,misal,sabudana khichdi,sabudana vada,farali,koshimbir,bhadang,namkeen,mixture,chevdo,chivda,chevda,poha,jhalmuri,bhel,tamarind rice,pulihora,puliyogare,lemon rice,undhiyu,protein bar,brownie,mass gainer,energy bar,granola bar",
            "coconut,fox nut,nutmeg,doughnut,donut,water chestnut,chestnut",
        ),
        Group(
            Regex("\\bsoya?\\b|soybean|tofu"),
            "soy,soya,soybean,tofu,tempeh,edamame,miso,manchurian,schezwan,hakka,chow mein,chowmein,chopsuey,teriyaki,ramen,sushi,hot and sour,manchow,chilli potato,paneer chilli,chilli chicken,chilli paneer,fried rice,pad thai,bibimbap,protein bar,mass gainer,nugget,sausage,textured vegetable protein",
        ),
        Group(
            Regex("\\begg|\\banda\\b|\\beggs\\b"),
            "egg,anda,omelette,omelet,scrambled,meringue,mayonnaise,mayo,french toast,bombay toast,custard,tiramisu,macaron,cake,pastry,muffin,cupcake,brownie,pancake,waffle,donut,doughnut,caesar,thousand island,tartar sauce,coleslaw,russian salad,mughlai paratha,noodle egg,carbonara,cobb,club sandwich,macaroon,souffle",
            "eggplant,custard apple,rice cake,puffed rice cake",
            flag = { f -> if (f.containsEgg) true else if (Regex("egg ?-?(less|free)", RegexOption.IGNORE_CASE).containsMatchIn(f.name)) false else null },
        ),
        Group(
            Regex("shell ?fish|prawn|shrimp|crab|lobster|crustacean|seafood|sea food|jhinga"),
            "shellfish,prawn,shrimp,crab,lobster,squid,calamari,mussel,clam,oyster,scallop,octopus,jhinga,chingri,chemmeen,seafood,california roll",
        ),
        Group(
            Regex("^fish|\\bfish\\b|seafood|sea food|machh?i|machli"),
            "fish,rohu,katla,hilsa,ilish,pomfret,surmai,bangda,mackerel,tuna,salmon,sardine,mathi,anchovy,nethili,tilapia,basa,rawas,bombil,cod,trout,haddock,herring,eel,macher,machh,machhi,machli,meen,maach,karimeen,caesar,worcestershire,seafood,sushi salmon,california roll",
        ),
        Group(
            Regex("sesame|\\btil\\b|tahini"),
            "sesame,til,tal,tahini,hummus,falafel,baba ganoush,gajak,rewri,mezze,bagel,chikki,tal sankali,dhokla,khaman,handvo,patra,muthia,khakhra,burger bun,bun,sushi,bibimbap,teriyaki",
            "til oil free",
        ),
        Group(Regex("mustard|sarson|kasundi"), "mustard,sarson,kasundi,rai,shorshe,honey mustard,pickle,athanu,achar,mango relish"),
    )

    /** Words people add that say nothing about a food, and ways to write "none". */
    private val noise = setOf("allergy", "allergic", "allergie", "intolerance", "intolerant", "product", "products", "free", "to", "food", "foods", "any", "all", "items", "no", "avoid", "the", "i", "am", "my")
    private val nothing = setOf("none", "nil", "na", "n a", "nothing", "no", "nope", "not applicable", "no allergies", "no allergy", "-")

    private fun terms(typed: String): List<String> = typed.lowercase()
        .split(Regex("[,;/\\n&+|.]|\\band\\b|\\bor\\b")).map { it.trim() }.filter { it.length >= 2 && it !in nothing }

    /** A test that is true for foods this person can have. Built once for a list of foods. */
    fun filterFor(vararg typed: String): (FoodItem) -> Boolean {
        val found = mutableSetOf<Group>()
        val plain = mutableListOf<String>()
        typed.flatMap { terms(it) }.forEach { t ->
            // "Coconut milk" or "peanut butter" isn't a dairy allergy.
            val plantMilk = Regex("(coconut|almond|soya?|oat|rice|cashew) milk").containsMatchIn(t) || "peanut butter" in t
            val g = groups.filterIndexed { i, g -> g.typed.containsMatchIn(t) && !(plantMilk && i == 0) }
            found += g
            if (g.isEmpty() || plantMilk) norm(t).split(' ').filter { it.isNotBlank() && it !in noise }.joinToString(" ").takeIf { it.length >= 2 }?.let { plain += it }
        }
        if (found.isEmpty() && plain.isEmpty()) return { true }
        return { f ->
            val name = norm(f.name)
            found.none { it.inFood(f, name) } && plain.none { it in name }
        }
    }
}
