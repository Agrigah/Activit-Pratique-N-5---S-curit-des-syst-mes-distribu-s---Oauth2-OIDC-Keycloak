package com.atiqaessayouti.customerservice;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.math.BigDecimal;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/customers")
public class CustomerController {
  public record Customer(Long id, String name, String email) {}
  private final Map<Long,Customer> data = new ConcurrentHashMap<>();
  private final AtomicLong sequence = new AtomicLong(2);
  public CustomerController() { for (Customer x : List.of(new Customer(1L,"Amine Alaoui","amine@example.test"),new Customer(2L,"Sara Idrissi","sara@example.test"))) data.put(x.id(),x); }
  @GetMapping public List<Customer> all() { return data.values().stream().sorted(Comparator.comparing(Customer::id)).toList(); }
  @GetMapping("/{id}") public Customer get(@PathVariable Long id) { var x=data.get(id); if(x==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND); return x; }
  private void validate(Customer x) { if(x.name()==null || x.name().isBlank() || x.email()==null || !x.email().contains("@")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Données invalides"); }
  @PostMapping @ResponseStatus(HttpStatus.CREATED) public Customer add(@RequestBody Customer x) { validate(x); var y=new Customer(sequence.incrementAndGet(),x.name(),x.email()); data.put(y.id(),y); return y; }
  @PutMapping("/{id}") public Customer update(@PathVariable Long id,@RequestBody Customer x) { validate(x); var y=new Customer(id,x.name(),x.email()); if(data.replace(id,y)==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND); return y; }
  @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@PathVariable Long id) { if(data.remove(id)==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
}
