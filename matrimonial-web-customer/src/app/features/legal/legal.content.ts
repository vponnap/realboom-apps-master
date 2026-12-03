import { LegalKind } from './legal.constants';

/** What the texts need to know about the deployment (all from the branding JSON; blanks show as visible placeholders). */
export interface LegalContext {
  appName: string;
  legalName?: string;
  legalAddress?: string;
  grievanceOfficer?: string;
  grievanceEmail?: string;
  supportEmail?: string;
}

export interface LegalSection {
  heading: string;
  paragraphs: string[];
  bullets?: string[];
}

export interface LegalDoc {
  title: string;
  intro: string;
  sections: LegalSection[];
}

/** A blank company detail shows as a bracketed placeholder, so it cannot be missed before launch. */
function fill(value: string | undefined, placeholder: string): string {
  return value?.trim() ? value.trim() : `[${placeholder}]`;
}

function grievance(ctx: LegalContext): LegalSection {
  const officer = fill(ctx.grievanceOfficer, 'Grievance Officer name');
  const email = fill(ctx.grievanceEmail || ctx.supportEmail, 'grievance e-mail address');
  return {
    heading: 'Contact and grievances',
    paragraphs: [
      `If you have a question, a complaint or a request about your data or your account, write to our Grievance Officer: ${officer}, ${fill(ctx.legalName, 'company legal name')}, ${fill(ctx.legalAddress, 'registered address')}, e-mail ${email}.`,
      'We will acknowledge your message and reply within the time the law requires.',
    ],
  };
}

/** The Terms of Use. English draft: review it with your legal adviser before the public launch. */
function terms(ctx: LegalContext): LegalDoc {
  const company = fill(ctx.legalName, 'company legal name');
  return {
    title: 'Terms of Use',
    intro: `These Terms of Use apply to your use of ${ctx.appName}, an online matrimony service operated by ${company}, ${fill(ctx.legalAddress, 'registered address')} ("we", "us"). By creating an account or using the service you agree to them. If you do not agree, please do not use the service.`,
    sections: [
      {
        heading: 'Who can use the service',
        paragraphs: ['The service is for people who are looking for a life partner for themselves or, with their consent, for a family member.'],
        bullets: [
          'You must be at least 18 years old if you are a woman and at least 21 if you are a man, or the minimum marriage age that applies to you under the law.',
          'You must be legally free to marry under the law that applies to you.',
          'You may have only one account.',
        ],
      },
      {
        heading: 'Your account',
        paragraphs: [
          'Give accurate details when you register and keep them up to date. Keep your sign-in codes private. You are responsible for what happens under your account. Tell us at once if you think someone else has used it.',
        ],
      },
      {
        heading: 'Your profile and content',
        paragraphs: [
          'You are responsible for the information, photos and messages you post. Photos must be of you and must not be of someone else. We review new profiles before other members can see them, and we may ask you to change, or remove, anything that breaks these Terms.',
          'You keep ownership of your content. You allow us to store it and to show it to other members as your privacy settings permit, and to our staff who review profiles and handle reports.',
        ],
      },
      {
        heading: 'Acceptable use',
        paragraphs: ['You must not:'],
        bullets: [
          'give false or misleading information, or pretend to be another person;',
          'harass, abuse, threaten or pressure any member;',
          'ask other members for money, or use the service for fraud, advertising or any commercial purpose;',
          'share another person\'s contact details or photos without their permission;',
          'copy members\' information, or use bots or other automatic tools on the service;',
          'post anything unlawful, obscene or hateful.',
        ],
      },
      {
        heading: 'Interests and messages',
        paragraphs: [
          'You can send an interest to a member whose profile you can see. Members can message each other only after an interest has been accepted. Respect a decline. We may limit how many interests or messages you can send, to prevent abuse.',
        ],
      },
      {
        heading: 'Membership, credits and payments',
        paragraphs: [
          'Some features need a paid membership or credits. Prices and what each plan includes are shown in the app before you pay. A membership is activated by our team once your payment has been confirmed. Refunds, if any, follow the policy shown when you buy.',
        ],
      },
      {
        heading: 'Your safety',
        paragraphs: [
          'We review profiles, but we cannot check everything a member tells us. Take care when you deal with people you have met online: check details independently, involve your family, meet first in a public place, and never send money. If a profile or message worries you, report it from the member\'s profile.',
        ],
      },
      {
        heading: 'Suspension and ending your account',
        paragraphs: [
          'We may suspend or remove an account that breaks these Terms or puts others at risk. You can deactivate or permanently delete your account yourself in Settings, under Account & security.',
        ],
      },
      {
        heading: 'What we do not promise',
        paragraphs: [
          'The service is provided as it is. We do not promise that you will find a match or get married, that members\' information is complete or correct, or that the service will always be available and error free. We are not responsible for what members say or do.',
        ],
      },
      {
        heading: 'Limit of our liability',
        paragraphs: [
          'As far as the law allows, we are not liable for indirect or consequential loss arising from your use of the service. Nothing in these Terms limits any liability that the law does not allow us to limit.',
        ],
      },
      {
        heading: 'Changes',
        paragraphs: ['We may update the service and these Terms. When we make an important change we will tell you in the app. If you keep using the service after a change, you accept the new Terms.'],
      },
      {
        heading: 'Governing law',
        paragraphs: [`These Terms are governed by the laws of India. The courts at ${fill(undefined, 'city')} have jurisdiction, subject to any rights you have under consumer law.`],
      },
      grievance(ctx),
    ],
  };
}

/** The Privacy Policy. English draft: review it with your legal adviser before the public launch. */
function privacy(ctx: LegalContext): LegalDoc {
  const company = fill(ctx.legalName, 'company legal name');
  return {
    title: 'Privacy Policy',
    intro: `This policy explains what personal information ${company} ("we", "us") collects through ${ctx.appName}, why we use it, who can see it, and the choices you have.`,
    sections: [
      {
        heading: 'What we collect',
        paragraphs: ['We collect the information you give us and the information created when you use the service:'],
        bullets: [
          'Account details: your name, mobile number, e-mail address and sign-in records.',
          'Profile details: date of birth, gender, religion, community, mother tongue, education, profession, income range (if you give it), family details, "about me", partner preferences and your photos.',
          'Verification: whether your mobile number, e-mail and photo are verified.',
          'Activity: interests sent and received, messages and attachments, profiles you view, shortlist and block lists, and reports you make.',
          'Membership and payments: the plan you chose and the payment confirmation details you give us. Card or UPI details are handled by the payment provider, not stored by us.',
          'Technical data: device and browser type, language and log data needed to run and protect the service.',
        ],
      },
      {
        heading: 'Why we use it, and your consent',
        paragraphs: [
          'We use your information to create and show your profile, suggest matches, let you send interests and messages, review profiles and handle reports, verify accounts, send you notices (by app, SMS, e-mail or push notification), take payments, give support, keep the service safe, and meet legal duties.',
          'We rely on your consent, which you give when you register and through the settings you choose, and on legal duties. You can withdraw consent at any time by changing your settings or deleting your account; this does not affect what we did before.',
        ],
      },
      {
        heading: 'Who can see your information',
        paragraphs: ['Other members see your profile only as your privacy settings allow, and only after it has been approved. Your contact details are not shown to other members unless your settings permit it.'],
        bullets: [
          'Our staff see information they need to review profiles, handle reports and give support.',
          'Service providers help us run the service (for example hosting, SMS and e-mail delivery, push notifications and payment handling). They may use your information only to do that work for us.',
          'We may share information with courts, the police or other authorities when the law requires it, or to protect the safety of our members.',
        ],
      },
      {
        heading: 'How long we keep it',
        paragraphs: [
          'We keep your information while your account is active. When you delete your account we delete your profile and activity, except records we must keep by law (for example payment records) or need to deal with abuse, which we keep only as long as required.',
        ],
      },
      {
        heading: 'Keeping it safe',
        paragraphs: [
          'Data travels over secure (HTTPS) connections and access is limited to people who need it. No system is perfectly secure, so please also protect your own sign-in codes and devices.',
        ],
      },
      {
        heading: 'Your rights and choices',
        bullets: [
          'See and correct your details in Profile.',
          'Choose what other members can see in your privacy settings, and how you are notified in Settings.',
          'Deactivate or permanently delete your account in Settings, under Account & security.',
          'Ask us for a copy of your data, or to correct or erase it, by writing to the Grievance Officer below.',
        ],
        paragraphs: ['You have these choices:'],
      },
      {
        heading: 'Children',
        paragraphs: ['The service is not for anyone under 18. We do not knowingly collect information from children, and we remove it if we find it.'],
      },
      {
        heading: 'Browser storage',
        paragraphs: ['The web app stores your sign-in and your choices (language and theme) in your browser. We do not use this for advertising.'],
      },
      {
        heading: 'Changes to this policy',
        paragraphs: ['We may update this policy. When we make an important change we will tell you in the app.'],
      },
      grievance(ctx),
    ],
  };
}

/** The text of one legal document for this deployment. */
export function buildLegalDoc(kind: LegalKind, ctx: LegalContext): LegalDoc {
  return kind === 'terms' ? terms(ctx) : privacy(ctx);
}
