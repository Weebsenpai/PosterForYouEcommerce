package com.pfy.order;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.security.AuthUser;
import com.pfy.security.Requires;

@RestController
@RequestMapping("/api/orders")
@Requires
public class InvoiceController {

    private final InvoiceService invoices;

    public InvoiceController(InvoiceService invoices) {
        this.invoices = invoices;
    }

    @GetMapping("/{id}/invoice")
    public ResponseEntity<byte[]> invoice(AuthUser user, @PathVariable long id) {
        InvoiceService.Invoice inv = invoices.forOrder(user, id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(inv.number() + ".pdf").build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store").body(inv.pdf());
    }
}
