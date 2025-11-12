package org.example;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Slf4j
@SpringBootApplication

public class CrptApi {
    public static void main(String[] args) {
        SpringApplication.run(CrptApi.class, args);
    }
}

@Slf4j
class LimitApi {
    private final ConcurrentHashMap<Instant,Product> counterMap;
    private final long timeUnitCount;
    private final int requestLimit;

    public LimitApi(TimeUnit timeUnit, int requestLimit) {
        counterMap = new ConcurrentHashMap<>();
        timeUnitCount = convertUnit(timeUnit);
        this.requestLimit = requestLimit;
    }

    private long convertUnit(TimeUnit timeUnit) {
        switch (timeUnit) {
            case NANOSECONDS -> {           return 1L; }
            case MICROSECONDS -> {      return 1_000L; }
            case MILLISECONDS -> {  return 1_000_000L; }
            case SECONDS -> {   return 1_000_000_000L; }
            case MINUTES -> {  return 60_000_000_000L; }
            case HOURS -> { return 3_600_000_000_000L; }
            case DAYS -> { return 86_400_000_000_000L; }
            default -> {                    return 0L; }
        }
    }

    private void fixHistory() {
        if(counterMap.isEmpty()) return;
        long nanoseconds;
        Iterator<Map.Entry<Instant, Product>> iterator = counterMap.entrySet().iterator();
        Map.Entry<Instant, Product> entry;
        while (iterator.hasNext()) {
            entry = iterator.next();
            Duration duration = Duration.between(entry.getKey(), Instant.now());
            nanoseconds = duration.toNanos();
            if (nanoseconds > timeUnitCount) {
                iterator.remove();
            }
        }
    }

    public synchronized boolean approvedRequest(Product product) {
        fixHistory();
        if (counterMap.size() >= requestLimit) {
            return false;
        } else {
            counterMap.put(Instant.now(),product);
            return true;
        }
    }
}

@Slf4j
@RestController
@RequestMapping("/api/v3")
class ControllerAPI {

    private final ServiceProduct serviceProduct;
    private final LimitApi limit;

    public ControllerAPI(ServiceProduct serviceProduct, String[] args) {
        this.limit = new LimitApi(TimeUnit.SECONDS, 1);
        this.serviceProduct = serviceProduct;

    }

    @PostMapping
    private ResponseEntity create(@RequestBody Product product) {
        Product newProduct = serviceProduct.create(product);
        return limit.approvedRequest(product) ?
                ResponseEntity.ok(newProduct) :
                ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(product);
    }
}

@Slf4j
@Service
class ServiceProduct implements DefaultService<Product> {

    @Override
    public Product create(Product product) {
        return (product.getDocument() == null) ?
                new Product(new File(""), product.getSign()) :
                new Product(new File(product.getDocument().getName()), product.getSign());
    }
}

interface DefaultService<T> {
    T create(T item);
}

@AllArgsConstructor
@Getter
@Setter
class Product {
    private File document;
    private String sign;
}