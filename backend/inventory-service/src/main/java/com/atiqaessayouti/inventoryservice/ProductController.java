package com.atiqaessayouti.inventoryservice;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.math.BigDecimal;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/products")
public class ProductController {
  public record Product(Long id, String name, BigDecimal price) {}
  private final Map<Long,Product> data = new ConcurrentHashMap<>();
  private final AtomicLong sequence = new AtomicLong(2);
  public ProductController() { for (Product x : List.of(new Product(1L,"Laptop",new BigDecimal("5500.00")),new Product(2L,"Clavier",new BigDecimal("250.00")))) data.put(x.id(),x); }
  @GetMapping public List<Product> all() { return data.values().stream().sorted(Comparator.comparing(Product::id)).toList(); }
  @GetMapping("/{id}") public Product get(@PathVariable Long id) { var x=data.get(id); if(x==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND); return x; }
  private void validate(Product x) { if(x.name()==null || x.name().isBlank() || x.price()==null || x.price().signum()<0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Données invalides"); }
  @PostMapping @ResponseStatus(HttpStatus.CREATED) public Product add(@RequestBody Product x) { validate(x); var y=new Product(sequence.incrementAndGet(),x.name(),x.price()); data.put(y.id(),y); return y; }
  @PutMapping("/{id}") public Product update(@PathVariable Long id,@RequestBody Product x) { validate(x); var y=new Product(id,x.name(),x.price()); if(data.replace(id,y)==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND); return y; }
  @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@PathVariable Long id) { if(data.remove(id)==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
}
