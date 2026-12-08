package com.atiqaessayouti.billingservice;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/bills")
public class BillingController {
  record Customer(Long id,String name,String email) {}
  record Product(Long id,String name,BigDecimal price) {}
  record Bill(Long id,Customer customer,Product product,int quantity,BigDecimal total) {}
  private final RestClient customers,products;
  public BillingController(@Value("${customer.url}") String customerUrl,@Value("${inventory.url}") String inventoryUrl) { customers=RestClient.create(customerUrl); products=RestClient.create(inventoryUrl); }
  @GetMapping public List<Bill> all(JwtAuthenticationToken jwt) { return List.of(get(1L,jwt)); }
  @GetMapping("/{id}") public Bill get(@PathVariable Long id,JwtAuthenticationToken jwt) {
    if(id!=1L) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    String token=jwt.getToken().getTokenValue();
    Customer customer=customers.get().uri("/api/customers/1").headers(h->h.setBearerAuth(token)).retrieve().body(Customer.class);
    Product product=products.get().uri("/api/products/1").headers(h->h.setBearerAuth(token)).retrieve().body(Product.class);
    return new Bill(id,customer,product,2,product.price().multiply(BigDecimal.valueOf(2)));
  }
}
