package com.pfy.order;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.pfy.common.ApiException;
import com.pfy.security.AuthUser;
import com.pfy.security.Role;

/** Builds a PDF invoice for an order the buyer has paid for. The built-in PDF fonts have no rupee sign, so amounts read "Rs.". */
@Service
public class InvoiceService {

    /** Only orders that were actually paid get an invoice. */
    private static final Set<String> BILLABLE = Set.of("confirmed", "processing", "shipped", "delivered", "refunded");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).withZone(ZoneId.of("Asia/Kolkata"));
    private static final Color INK = new Color(0x0F, 0x0F, 0x0F);
    private static final Color MUTED = new Color(0x6B, 0x72, 0x80);
    private static final Color LINE = new Color(0xE5, 0xE5, 0xE0);

    public record Invoice(String number, byte[] pdf) {}

    private final OrderService orders;
    private final JdbcClient jdbc;

    public InvoiceService(OrderService orders, JdbcClient jdbc) {
        this.orders = orders;
        this.jdbc = jdbc;
    }

    public Invoice forOrder(AuthUser user, long orderId) {
        if (user.is(Role.SELLER)) throw ApiException.notFound("Order not found"); // sellers only ever see their own lines, never a full invoice
        OrderDto o = orders.get(user, orderId); // 404 unless this is the buyer's own order (or an admin)
        if (!BILLABLE.contains(o.status())) throw ApiException.conflict("An invoice is available once the order is paid");
        String email = jdbc.sql("SELECT email FROM users WHERE id = :id").param("id", Long.parseLong(o.buyerId())).query(String.class).optional().orElse("");
        String number = "INV-" + o.createdAt().atZone(ZoneId.of("Asia/Kolkata")).getYear() + "-" + String.format("%06d", Long.parseLong(o.id()));
        return new Invoice(number, render(o, number, email));
    }

    private byte[] render(OrderDto o, String number, String buyerEmail) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 48, 48, 48, 48);
        try {
            PdfWriter.getInstance(doc, out);
            doc.addTitle("Invoice " + number);
            doc.addAuthor("PosterForYou");
            doc.open();

            Font brand = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 22, INK);
            Font h = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, INK);
            Font p = FontFactory.getFont(FontFactory.HELVETICA, 10, INK);
            Font small = FontFactory.getFont(FontFactory.HELVETICA, 9, MUTED);

            PdfPTable head = new PdfPTable(new float[] {3, 2});
            head.setWidthPercentage(100);
            head.addCell(cell(new Phrase("PosterForYou", brand), Element.ALIGN_LEFT, false));
            Paragraph meta = new Paragraph();
            meta.setAlignment(Element.ALIGN_RIGHT);
            meta.add(new Phrase("INVOICE\n", h));
            meta.add(new Phrase(number + "\n", p));
            meta.add(new Phrase("Date: " + DATE.format(o.createdAt()) + "\nOrder #" + o.id(), small));
            PdfPCell mc = new PdfPCell();
            mc.addElement(meta);
            mc.setBorder(Rectangle.NO_BORDER);
            head.addCell(mc);
            doc.add(head);
            doc.add(space(18));

            PdfPTable parties = new PdfPTable(new float[] {1, 1});
            parties.setWidthPercentage(100);
            parties.addCell(block("Billed to", o.buyerName() + "\n" + buyerEmail, h, p));
            var a = o.shippingAddress();
            parties.addCell(block("Ship to", a.street() + "\n" + a.city() + ", " + a.state() + " " + a.zip() + "\n" + a.country(), h, p));
            doc.add(parties);
            doc.add(space(16));

            PdfPTable t = new PdfPTable(new float[] {5, 1.2f, 0.9f, 1.6f, 1.8f});
            t.setWidthPercentage(100);
            for (String col : new String[] {"Item", "Size", "Qty", "Price", "Amount"}) {
                PdfPCell c = new PdfPCell(new Phrase(col, h));
                c.setBorder(Rectangle.BOTTOM);
                c.setBorderColor(INK);
                c.setPadding(6);
                c.setHorizontalAlignment("Item".equals(col) || "Size".equals(col) ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
                t.addCell(c);
            }
            for (OrderDto.Item i : o.items()) {
                BigDecimal line = i.product().price().multiply(BigDecimal.valueOf(i.quantity()));
                row(t, p, i.product().title(), i.size(), Integer.toString(i.quantity()), money(i.product().price()), money(line));
            }
            doc.add(t);
            doc.add(space(10));

            PdfPTable totals = new PdfPTable(new float[] {3, 1.6f});
            totals.setWidthPercentage(46);
            totals.setHorizontalAlignment(Element.ALIGN_RIGHT);
            total(totals, "Subtotal", money(o.subtotal()), p, false);
            if (o.discount() != null && o.discount().signum() > 0) {
                total(totals, "Discount" + (o.couponCode() == null ? "" : " (" + o.couponCode() + ")"), "- " + money(o.discount()), p, false);
            }
            total(totals, "Shipping", money(o.shipping()), p, false);
            total(totals, "Total", money(o.total()), h, true);
            doc.add(totals);
            doc.add(space(20));

            String method = "razorpay".equals(o.paymentMethod()) ? "Razorpay (online payment)" : o.paymentMethod();
            doc.add(new Paragraph("Payment: " + method + "   |   Status: " + o.status(), small));
            doc.add(space(4));
            doc.add(new Paragraph("Posters are made and sold by independent artists through PosterForYou. This is a computer-generated invoice and needs no signature.", small));
            doc.close();
        } catch (DocumentException e) {
            throw new IllegalStateException("Could not build the invoice", e);
        }
        return out.toByteArray();
    }

    private static Paragraph space(float pts) {
        Paragraph s = new Paragraph(" ");
        s.setLeading(pts);
        return s;
    }

    private static PdfPCell cell(Phrase ph, int align, boolean border) {
        PdfPCell c = new PdfPCell(ph);
        c.setHorizontalAlignment(align);
        if (!border) c.setBorder(Rectangle.NO_BORDER);
        return c;
    }

    private static PdfPCell block(String title, String text, Font h, Font p) {
        Paragraph para = new Paragraph();
        para.add(new Phrase(title.toUpperCase() + "\n", h));
        para.add(new Phrase(text, p));
        PdfPCell c = new PdfPCell();
        c.addElement(para);
        c.setBorder(Rectangle.NO_BORDER);
        return c;
    }

    private static void row(PdfPTable t, Font f, String... cols) {
        for (int i = 0; i < cols.length; i++) {
            PdfPCell c = new PdfPCell(new Phrase(cols[i], f));
            c.setBorder(Rectangle.BOTTOM);
            c.setBorderColor(LINE);
            c.setPadding(6);
            c.setHorizontalAlignment(i < 2 ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
            t.addCell(c);
        }
    }

    private static void total(PdfPTable t, String label, String value, Font f, boolean strong) {
        List<String> texts = List.of(label, value);
        for (int i = 0; i < 2; i++) {
            PdfPCell c = new PdfPCell(new Phrase(texts.get(i), f));
            c.setBorder(strong ? Rectangle.TOP : Rectangle.NO_BORDER);
            c.setBorderColor(INK);
            c.setPadding(4);
            c.setHorizontalAlignment(i == 0 ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
            t.addCell(c);
        }
    }

    private static String money(BigDecimal v) {
        return "Rs. " + v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
