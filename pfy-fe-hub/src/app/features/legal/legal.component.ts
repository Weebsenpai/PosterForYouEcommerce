import { Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';

interface Section { heading: string; body: string[] }
interface Doc { title: string; accent: string; updated: string; intro: string; sections: Section[] }

/**
 * Default policy text for the shop. These are sensible starting points, NOT legal advice: the owner should review
 * every page (especially the return window, delivery times and contact address) before taking real orders.
 */
const DOCS: Record<string, Doc> = {
  terms: {
    title: 'Terms of', accent: 'Service', updated: 'December 2026',
    intro: 'By using PosterForYou you agree to these terms. Please read them before placing an order or listing a poster.',
    sections: [
      { heading: 'Our marketplace', body: ['PosterForYou connects independent artists (sellers) with people who want to buy prints (buyers). Sellers are responsible for their listings; we provide the platform, checkout and support.'] },
      { heading: 'Accounts', body: ['You must give accurate details and keep your password private. You are responsible for activity on your account. We may make an account inactive or block it if it breaks these terms, puts others at risk or is used for fraud.'] },
      { heading: 'Orders and prices', body: ['Prices are shown in Indian rupees (₹). The price and stock are confirmed when you place the order; the total you see at checkout is the total you pay, including shipping and any coupon.', 'An order is accepted once it is confirmed on screen. We may cancel an order if an item turns out to be unavailable, and will refund anything you paid.'] },
      { heading: 'Seller content', body: ['Sellers must own, or have permission to sell, every image they list. Content that infringes copyright, is unlawful or is offensive will be removed and may lead to the account being blocked.'] },
      { heading: 'Liability', body: ['We take care to keep the service available and accurate, but it is provided as is. To the extent the law allows, our liability for any order is limited to the amount you paid for it.'] },
      { heading: 'Changes', body: ['We may update these terms from time to time. Continuing to use the site after a change means you accept the new terms.'] },
    ],
  },
  privacy: {
    title: 'Privacy', accent: 'Policy', updated: 'December 2026',
    intro: 'This page explains what we collect, why, and the choices you have.',
    sections: [
      { heading: 'What we collect', body: ['Account details (name, email, password stored only as a one-way hash), delivery addresses and phone numbers you enter, your orders, reviews and wishlist.', 'Basic site analytics: which pages are viewed and how many sign-ins happen. Page views use a random token stored in your browser, not your name or email, and no advertising cookies are used.'] },
      { heading: 'How we use it', body: ['To run your account, process and deliver orders, show sellers the orders for their posters, prevent fraud, send emails you ask for (such as a password reset) and improve the site.'] },
      { heading: 'Who sees it', body: ['A seller sees the name and delivery address of buyers who order their posters, so they can ship them. Delivery and payment partners receive only what they need to do their job. We do not sell your data.'] },
      { heading: 'Your choices', body: ['You can update your profile at any time. To ask for a copy of your data or for your account to be deleted, contact us using the details on the Contact page.'] },
      { heading: 'Security', body: ['Passwords are hashed, connections are encrypted and access to customer data is restricted. No system is perfectly secure, so please use a strong, unique password.'] },
    ],
  },
  returns: {
    title: 'Returns &', accent: 'Refunds', updated: 'December 2026',
    intro: 'We want you to love your poster. If something is not right, here is what we do.',
    sections: [
      { heading: 'Damaged or wrong item', body: ['If your poster arrives damaged or is not what you ordered, contact us within 7 days of delivery with a photo. We will send a replacement or refund you in full.'] },
      { heading: 'Changed your mind', body: ['Posters are printed for each order, so we cannot take back items that are in good condition unless they are faulty. You can cancel an order for free until it is marked as shipped, from your orders page.'] },
      { heading: 'How refunds work', body: ['Approved refunds go back to your original payment method. They normally show up within 5 to 7 working days.'] },
    ],
  },
  shipping: {
    title: 'Shipping', accent: 'Info', updated: 'December 2026',
    intro: 'How and when your posters reach you.',
    sections: [
      { heading: 'Delivery', body: ['Orders are prepared by the seller and handed to a courier. You will see the status change from processing to shipped, with a tracking number once it is on its way.'] },
      { heading: 'Cost', body: ['A flat shipping fee is added at checkout. Coupons may change the price of your items but the fee is always shown before you pay.'] },
      { heading: 'Packaging', body: ['Posters travel flat or rolled in a protective tube, depending on size, to keep them uncreased.'] },
    ],
  },
  faq: {
    title: 'Frequently asked', accent: 'questions', updated: 'December 2026',
    intro: 'Quick answers to the most common questions.',
    sections: [
      { heading: 'How do I sell my art?', body: ['Create a seller account, open your dashboard and add a poster with its images, sizes, price and stock.'] },
      { heading: 'Can I cancel an order?', body: ['Yes, from My Orders, until the seller marks it as shipped.'] },
      { heading: 'I forgot my password', body: ['Use "Forgot password" on the sign-in page and we will email you a link that works for 30 minutes.'] },
      { heading: 'Which sizes are available?', body: ['Each poster lists the sizes its artist offers. Pick one on the poster page before adding it to your cart.'] },
    ],
  },
  contact: {
    title: 'Contact', accent: 'us', updated: 'December 2026',
    intro: 'Questions about an order, a poster or your account? We are happy to help.',
    sections: [
      { heading: 'Email', body: ['support@posterforyou.example'] },
      { heading: 'Before you write', body: ['Please include your order number (shown on My Orders) so we can find it quickly. We usually reply within two working days.'] },
    ],
  },
};

@Component({
  selector: 'app-legal',
  standalone: true,
  imports: [RouterLink],
  template: `
    <article class="page-enter bg-[#F8F7F4] py-14">
      <div class="container" style="max-width: 760px">
        <a routerLink="/" class="text-sm text-[#6B7280] no-underline hover:text-[#0F0F0F]">← Home</a>
        <h1 class="font-display font-extrabold mt-4 mb-2" style="font-size: clamp(2rem, 5vw, 3.25rem); letter-spacing: -0.03em">
          {{ doc.title }} <em class="font-accent text-[#E84040]">{{ doc.accent }}</em>
        </h1>
        <p class="text-xs text-[#6B7280] mb-8">Last updated {{ doc.updated }}</p>
        <p class="text-lg text-[#374151] leading-relaxed mb-10">{{ doc.intro }}</p>
        @for (s of doc.sections; track s.heading) {
          <section class="mb-8">
            <h2 class="font-display text-xl font-bold mb-2">{{ s.heading }}</h2>
            @for (p of s.body; track p) { <p class="text-[#374151] leading-relaxed mb-3">{{ p }}</p> }
          </section>
        }
      </div>
    </article>
  `,
})
export class LegalComponent {
  doc: Doc = DOCS[inject(ActivatedRoute).snapshot.data['page']] ?? DOCS['terms'];
}
