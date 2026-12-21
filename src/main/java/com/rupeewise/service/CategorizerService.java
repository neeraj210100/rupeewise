package com.rupeewise.service;

import com.rupeewise.domain.Category;
import com.rupeewise.domain.TxnType;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Smart categorisation: maps free-text descriptions (merchant names, UPI remarks) common in India
 * to a category. Matching is word-boundary based so that e.g. "ola" does not match "cola".
 * Order matters: more specific brands come first (e.g. JioHotstar before Jio).
 */
@Service
public class CategorizerService {

    private final Map<Category, Pattern> rules = new LinkedHashMap<>();

    public CategorizerService() {
        add(Category.SALARY, "salary", "payroll", "stipend");
        add(Category.FREELANCE, "freelance", "invoice", "client payment", "consulting");
        add(Category.INTEREST, "interest", "dividend", "fd maturity");
        add(Category.ENTERTAINMENT, "netflix", "spotify", "hotstar", "jiohotstar", "prime video", "bookmyshow", "pvr", "inox",
                "youtube", "movie", "gaming", "sonyliv", "zee5");
        add(Category.TRAVEL, "irctc", "makemytrip", "goibibo", "flight", "indigo", "air india", "hotel", "oyo", "airbnb",
                "redbus", "vacation", "trip");
        add(Category.FOOD, "swiggy", "zomato", "restaurant", "cafe", "dominos", "domino's", "mcdonalds", "mcdonald's", "kfc",
                "starbucks", "biryani", "eatsure", "pizza", "burger", "chai", "dining", "lunch", "dinner", "breakfast");
        add(Category.GROCERIES, "bigbasket", "blinkit", "zepto", "instamart", "dmart", "grocery", "groceries", "vegetables",
                "milk", "jiomart", "kirana", "fruits");
        add(Category.TRANSPORT, "uber", "ola", "rapido", "metro", "petrol", "fuel", "diesel", "fastag", "auto", "cab", "bus",
                "parking", "toll");
        add(Category.SHOPPING, "amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "mall", "clothes", "shoes", "decathlon");
        add(Category.RENT, "rent", "maintenance", "society", "landlord", "pg");
        add(Category.EMI, "emi", "loan", "credit card bill", "card payment");
        add(Category.INVESTMENT, "sip", "mutual fund", "zerodha", "groww", "ppf", "nps", "stocks", "upstox", "kuvera", "gold bond");
        add(Category.HEALTH, "pharmacy", "apollo", "medplus", "1mg", "pharmeasy", "hospital", "doctor", "clinic", "gym", "cult",
                "medicine", "diagnostic");
        add(Category.EDUCATION, "udemy", "coursera", "tuition", "school", "college", "fees", "byju", "unacademy", "course");
        add(Category.BILLS, "electricity", "bescom", "airtel", "jio", "broadband", "recharge", "water bill", "gas", "lpg",
                "wifi", "bill", "postpaid", "dth", "tata power", "insurance", "lic");
    }

    private void add(Category category, String... keywords) {
        StringBuilder regex = new StringBuilder("(?<![\\p{L}\\p{N}])(?:");
        for (int i = 0; i < keywords.length; i++) {
            if (i > 0) regex.append('|');
            regex.append(Pattern.quote(keywords[i]));
        }
        regex.append(")(?![\\p{L}\\p{N}])");
        rules.put(category, Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE));
    }

    /** Best-effort category for a description; never returns a category of the wrong kind for the given type. */
    public Category suggest(String description, TxnType type) {
        Category fallback = type == TxnType.INCOME ? Category.OTHER_INCOME : Category.OTHER;
        if (description == null || description.isBlank()) return fallback;
        String text = description.toLowerCase(Locale.ROOT);
        for (var rule : rules.entrySet()) {
            if (rule.getKey().isIncome() == (type == TxnType.INCOME) && rule.getValue().matcher(text).find()) {
                return rule.getKey();
            }
        }
        return fallback;
    }
}
