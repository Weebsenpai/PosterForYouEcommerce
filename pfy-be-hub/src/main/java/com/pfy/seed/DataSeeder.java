package com.pfy.seed;

import java.math.BigDecimal;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.pfy.config.AppProperties;
import com.pfy.product.ProductRepository;
import com.pfy.product.ProductRepository.NewProduct;
import com.pfy.security.Role;
import com.pfy.user.AuthService;
import com.pfy.user.UserRepository;

/**
 * Dev convenience: when the database is empty and app.seed.enabled=true, creates the same demo accounts and
 * posters the Angular app had as mock data. Production should set PFY_SEED=false and bootstrap a real admin
 * with PFY_ADMIN_EMAIL / PFY_ADMIN_PASSWORD instead.
 */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
    private static final String DEMO_PASSWORD = "password123";

    private final AppProperties props;
    private final UserRepository users;
    private final AuthService auth;
    private final ProductRepository products;
    private final String jdbcUrl;

    public DataSeeder(AppProperties props, UserRepository users, AuthService auth, ProductRepository products,
                      @Value("${spring.datasource.url}") String jdbcUrl) {
        this.jdbcUrl = jdbcUrl;
        this.props = props;
        this.users = users;
        this.auth = auth;
        this.products = products;
    }

    @Override
    public void run(ApplicationArguments args) {
        String adminEmail = props.admin().email();
        String adminPw = props.admin().password();
        if (adminEmail != null && !adminEmail.isBlank() && adminPw != null && adminPw.length() >= 8
                && !users.existsWithRole(Role.ADMIN)) {
            auth.createUserDirect("Administrator", adminEmail, adminPw, Role.ADMIN);
            log.info("Created admin account {}", adminEmail);
        }

        if (!props.seed().enabled() || users.count() > 0) return;
        // Demo accounts have a publicly known password: only ever create them in the throw-away embedded DB.
        if (!jdbcUrl.startsWith("jdbc:h2:")) {
            log.warn("Demo seeding is enabled but the database is not the embedded H2: skipping. Set PFY_SEED=false.");
            return;
        }

        auth.createUserDirect("Admin User", "admin@pfy.com", DEMO_PASSWORD, Role.ADMIN);
        long seller = auth.createUserDirect("Jane Seller", "seller@pfy.com", DEMO_PASSWORD, Role.SELLER);
        auth.createUserDirect("John Buyer", "buyer@pfy.com", DEMO_PASSWORD, Role.BUYER);

        String u = "https://images.unsplash.com/";
        String q = "?w=600&q=80";
        record P(String title, String desc, String price, String cat, String img, List<String> sizes, List<String> tags,
                 int stock, boolean featured, double rating, int reviews) {}
        List<P> seed = List.of(
                new P("Aurora Nebula", "A breathtaking cosmic poster featuring vibrant nebula colors.", "29.99", "abstract", "photo-1579547945413-497e1b99dac0", List.of("A3", "A2", "A1"), List.of("space", "cosmos", "colorful"), 50, true, 4.8, 24),
                new P("Mountain Silence", "Minimalist mountain landscape in black and white.", "24.99", "nature", "photo-1558618666-fcd25c85cd64", List.of("A4", "A3", "A2"), List.of("mountain", "minimal", "nature"), 30, true, 4.6, 18),
                new P("Jazz at Midnight", "Vintage-inspired jazz poster with deep blues and golds.", "34.99", "music", "photo-1536924940846-227afb31e2a5", List.of("A3", "A2", "18x24"), List.of("jazz", "vintage", "music"), 20, true, 4.9, 42),
                new P("Tokyo Neon", "Vibrant city night poster capturing Tokyo's electric energy.", "39.99", "city", "photo-1579762715118-a6f1d4b934f1", List.of("A2", "A1", "24x36"), List.of("tokyo", "city", "neon"), 15, false, 4.7, 31),
                new P("Sans Serif Dreams", "Bold typographic poster for the design-conscious.", "19.99", "typography", "photo-1507003211169-0a1dd7228f2d", List.of("A4", "A3", "A2"), List.of("typography", "design", "minimal"), 100, false, 4.4, 15),
                new P("Retro Surf", "Vintage surf culture poster with warm California vibes.", "27.99", "vintage", "photo-1534430480872-3498386e7856", List.of("A3", "A2", "18x24"), List.of("surf", "retro", "beach"), 40, false, 4.5, 22),
                new P("Abstract Flow", "Fluid abstract art in complementary earth tones.", "32.99", "abstract", "photo-1543857778-c4a1a9e0615f", List.of("A3", "A2", "A1"), List.of("abstract", "fluid", "art"), 25, false, 4.3, 11),
                new P("Forest Path", "Serene forest photography poster for calm spaces.", "22.99", "photography", "photo-1574169208507-84376144848b", List.of("A4", "A3", "A2"), List.of("forest", "nature", "calm"), 60, true, 4.6, 28),
                new P("Pastel Geometry", "Soft geometric shapes in pastel colors.", "18.99", "minimalist", "photo-1500462918059-b1a0cb512f1d", List.of("A4", "A3"), List.of("geometric", "pastel", "minimal"), 80, false, 4.2, 9),
                new P("Anime Warrior", "Epic anime character art in bold ink style.", "26.99", "anime", "photo-1524781289445-ddf8d5695e94", List.of("A3", "A2", "18x24"), List.of("anime", "character", "bold"), 35, true, 4.8, 55),
                new P("Paris in Rain", "Moody black and white street photography from Paris.", "31.99", "photography", "photo-1515405295579-ba7b45403062", List.of("A3", "A2", "A1"), List.of("paris", "rain", "moody"), 20, false, 4.7, 34),
                new P("Solar Eclipse", "Dramatic solar eclipse moment captured in vivid detail.", "44.99", "photography", "photo-1486325212027-8081e485255e", List.of("A2", "A1", "24x36"), List.of("eclipse", "dramatic", "nature"), 10, true, 4.9, 67));

        for (P p : seed) {
            products.insert(new NewProduct(seller, p.title(), p.desc(), new BigDecimal(p.price()), p.cat(),
                    List.of(u + p.img() + q), p.sizes(), p.tags(), p.stock(), p.featured(),
                    Math.round(p.rating() * p.reviews()), p.reviews()));
        }
        log.info("Seeded demo data: 3 users (password '{}') and {} posters", DEMO_PASSWORD, seed.size());
    }
}
