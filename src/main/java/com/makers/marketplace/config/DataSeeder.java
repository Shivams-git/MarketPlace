package com.makers.marketplace.config;

import com.makers.marketplace.domain.Product;
import com.makers.marketplace.domain.ProductStatus;
import com.makers.marketplace.domain.Role;
import com.makers.marketplace.domain.User;
import com.makers.marketplace.repository.ProductRepository;
import com.makers.marketplace.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(UserRepository userRepository,
                      ProductRepository productRepository,
                      PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }

        User claySeller = userRepository.save(new User(
                "elena@claystudio.local",
                passwordEncoder.encode("MakerPass123!"),
                "Elena Vance",
                "Earth & Kiln Ceramics",
                Role.SELLER
        ));

        User woodSeller = userRepository.save(new User(
                "marco@timbercraft.local",
                passwordEncoder.encode("MakerPass123!"),
                "Marco Silva",
                "Timber & Grain Workshop",
                Role.SELLER
        ));

        userRepository.save(new User(
                "aria@shopper.local",
                passwordEncoder.encode("ShopperPass123!"),
                "Aria Patel",
                null,
                Role.SHOPPER
        ));

        userRepository.save(new User(
                "liam@shopper.local",
                passwordEncoder.encode("ShopperPass123!"),
                "Liam Chen",
                null,
                Role.SHOPPER
        ));

        productRepository.saveAll(List.of(
                new Product(
                        claySeller,
                        "Speckled Stoneware Pour-Over Mug",
                        "Wheel-thrown stoneware mug glazed in warm oat speckle.",
                        "ceramics",
                        new BigDecimal("34.00"),
                        8,
                        "/assets/samples/stoneware-mug.jpg",
                        ProductStatus.PUBLISHED
                ),
                new Product(
                        claySeller,
                        "Handbuilt Matcha Bowl",
                        "Matte celadon ceramic chawan bowl fired in small batches.",
                        "ceramics",
                        new BigDecimal("52.00"),
                        1,
                        "/assets/samples/matcha-bowl.jpg",
                        ProductStatus.PUBLISHED
                ),
                new Product(
                        claySeller,
                        "Experimental Raw Clay Vase",
                        "Prototype fluted vase awaiting studio photography.",
                        "ceramics",
                        new BigDecimal("68.00"),
                        3,
                        null,
                        ProductStatus.DRAFT
                ),
                new Product(
                        woodSeller,
                        "Walnut Serving Board",
                        "Hand-oiled black walnut charcuterie board with chamfered edges.",
                        "woodwork",
                        new BigDecimal("65.00"),
                        5,
                        "/assets/samples/walnut-board.jpg",
                        ProductStatus.PUBLISHED
                ),
                new Product(
                        woodSeller,
                        "Carved Beechwood Coffee Scoop",
                        "Small-batch hand-carved coffee dosing scoop.",
                        "woodwork",
                        new BigDecimal("22.00"),
                        12,
                        "/assets/samples/coffee-scoop.jpg",
                        ProductStatus.PUBLISHED
                )
        ));
    }
}
