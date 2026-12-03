export type CellKind =
  | "text"
  | "image"
  | "status"
  | "currency"
  | "date"
  | "rating"
  | "boolean"
  | "number";

export interface ResourceColumn {
  key: string;
  label: string;
  kind?: CellKind;
  secondary?: string;
}

export interface ResourcePresentation {
  title: string;
  singular: string;
  description: string;
  columns: ResourceColumn[];
  hidden?: string[];
  heroImage?: string;
}

const technical = [
  "password",
  "idempotencyKey",
  "checkoutSessionId",
  "razorpayOrderId",
  "razorpayPaymentId",
  "razorpayRefundId",
  "location",
  "restaurantId",
  "categoryId",
  "customerId",
  "addressId",
  "paymentId",
  "internalOrderId",
  "foodItemId",
  "assignedAdminId",
  "adminId",
  "entityId",
];

export const presentations: Record<string, ResourcePresentation> = {
  restaurants: {
    title: "Restaurants", singular: "Restaurant", description: "Manage restaurant partners, availability and service coverage.", heroImage: "coverImage",
    columns: [
      { key: "logo", label: "Restaurant", kind: "image", secondary: "name" },
      { key: "city", label: "Location", secondary: "address" },
      { key: "cuisineTypes", label: "Cuisines" },
      { key: "rating", label: "Rating", kind: "rating" },
      { key: "deliveryTime", label: "Delivery", kind: "number" },
      { key: "status", label: "Status", kind: "status" },
    ], hidden: technical,
  },
  categories: {
    title: "Categories", singular: "Category", description: "Curate how customers discover cuisines and dishes.", heroImage: "imageUrl",
    columns: [
      { key: "imageUrl", label: "Category", kind: "image", secondary: "name" },
      { key: "description", label: "Description" },
      { key: "displayOrder", label: "Display order", kind: "number" },
      { key: "active", label: "Visibility", kind: "boolean" },
    ], hidden: technical,
  },
  foods: {
    title: "Food items", singular: "Food item", description: "Manage menus, pricing and item availability.", heroImage: "imageUrl",
    columns: [
      { key: "imageUrl", label: "Item", kind: "image", secondary: "name" },
      { key: "restaurantName", label: "Restaurant", secondary: "categoryName" },
      { key: "foodType", label: "Type", kind: "status" },
      { key: "price", label: "Price", kind: "currency", secondary: "discountPrice" },
      { key: "rating", label: "Rating", kind: "rating" },
      { key: "available", label: "Availability", kind: "boolean" },
    ], hidden: technical,
  },
  customers: {
    title: "Customers", singular: "Customer", description: "Review customer accounts, contact details and access status.", heroImage: "profileImage",
    columns: [
      { key: "profileImage", label: "Customer", kind: "image", secondary: "firstName" },
      { key: "email", label: "Contact", secondary: "mobile" },
      { key: "emailVerified", label: "Verified", kind: "boolean" },
      { key: "accountStatus", label: "Account", kind: "status" },
      { key: "createdAt", label: "Joined", kind: "date" },
    ], hidden: technical,
  },
  "admin-users": {
    title: "Admin users", singular: "Administrator", description: "Manage operations-team access and account status.", heroImage: "profileImage",
    columns: [
      { key: "profileImage", label: "Administrator", kind: "image", secondary: "firstName" },
      { key: "email", label: "Email", secondary: "mobile" },
      { key: "status", label: "Access", kind: "status" },
      { key: "createdAt", label: "Created", kind: "date" },
    ], hidden: technical,
  },
  orders: {
    title: "Orders", singular: "Order", description: "Track fulfilment, customer experience and order value.",
    columns: [
      { key: "orderNumber", label: "Order", secondary: "createdAt" },
      { key: "customerName", label: "Customer", secondary: "customerEmail" },
      { key: "restaurantName", label: "Restaurant" },
      { key: "totalAmount", label: "Total", kind: "currency" },
      { key: "paymentStatus", label: "Payment", kind: "status" },
      { key: "orderStatus", label: "Fulfilment", kind: "status" },
    ], hidden: technical,
  },
  payments: {
    title: "Payments & refunds", singular: "Payment", description: "Monitor collections, payment methods and refund activity.",
    columns: [
      { key: "orderNumber", label: "Order" },
      { key: "customerName", label: "Customer", secondary: "customerEmail" },
      { key: "amount", label: "Amount", kind: "currency" },
      { key: "paymentMethod", label: "Method" },
      { key: "paymentStatus", label: "Status", kind: "status" },
      { key: "createdAt", label: "Processed", kind: "date" },
    ], hidden: technical,
  },
  coupons: {
    title: "Coupons", singular: "Coupon", description: "Configure customer promotions and redemption limits.",
    columns: [
      { key: "code", label: "Coupon", secondary: "description" },
      { key: "discountValue", label: "Discount", secondary: "discountType" },
      { key: "minimumOrder", label: "Minimum order", kind: "currency" },
      { key: "expiryDate", label: "Expires", kind: "date" },
      { key: "usageLimit", label: "Usage limit", kind: "number" },
      { key: "active", label: "Status", kind: "boolean" },
    ], hidden: technical,
  },
  offers: {
    title: "Offers", singular: "Offer", description: "Manage platform and restaurant promotional campaigns.",
    columns: [
      { key: "title", label: "Offer", secondary: "description" },
      { key: "offerType", label: "Scope" },
      { key: "discountValue", label: "Discount", secondary: "discountType" },
      { key: "endDate", label: "Ends", kind: "date" },
      { key: "active", label: "Status", kind: "boolean" },
    ], hidden: technical,
  },
  reviews: {
    title: "Reviews", singular: "Review", description: "Moderate customer feedback and service quality.",
    columns: [
      { key: "customerName", label: "Customer" },
      { key: "restaurantName", label: "Restaurant", secondary: "foodItemName" },
      { key: "rating", label: "Rating", kind: "rating" },
      { key: "comment", label: "Feedback" },
      { key: "status", label: "Visibility", kind: "status" },
      { key: "createdAt", label: "Submitted", kind: "date" },
    ], hidden: technical,
  },
  "delivery-partners": {
    title: "Delivery partners", singular: "Delivery partner", description: "Manage fleet availability, assignments and partner quality.",
    columns: [
      { key: "name", label: "Partner", secondary: "mobile" },
      { key: "vehicleNumber", label: "Vehicle", secondary: "vehicleType" },
      { key: "rating", label: "Rating", kind: "rating" },
      { key: "availability", label: "Availability", kind: "status" },
      { key: "status", label: "Account", kind: "status" },
      { key: "currentOrderNumber", label: "Current order" },
    ], hidden: technical,
  },
  "support-tickets": {
    title: "Support tickets", singular: "Support ticket", description: "Resolve customer issues with clear ownership and priority.",
    columns: [
      { key: "subject", label: "Issue", secondary: "orderNumber" },
      { key: "customerName", label: "Customer", secondary: "customerEmail" },
      { key: "priority", label: "Priority", kind: "status" },
      { key: "status", label: "Status", kind: "status" },
      { key: "assignedAdminName", label: "Owner" },
      { key: "createdAt", label: "Opened", kind: "date" },
    ], hidden: technical,
  },
  notifications: {
    title: "Notifications", singular: "Notification", description: "Review customer communication and delivery status.",
    columns: [
      { key: "title", label: "Notification", secondary: "message" },
      { key: "customerName", label: "Recipient", secondary: "customerEmail" },
      { key: "type", label: "Type", kind: "status" },
      { key: "read", label: "Read", kind: "boolean" },
      { key: "createdAt", label: "Sent", kind: "date" },
    ], hidden: technical,
  },
  refunds: {
    title: "Refunds", singular: "Refund", description: "Track refunded payments and customer resolutions.",
    columns: [
      { key: "orderNumber", label: "Order" },
      { key: "customerName", label: "Customer", secondary: "customerEmail" },
      { key: "amount", label: "Amount", kind: "currency" },
      { key: "reason", label: "Reason" },
      { key: "status", label: "Status", kind: "status" },
      { key: "createdAt", label: "Completed", kind: "date" },
    ], hidden: technical,
  },
  settings: {
    title: "Settings", singular: "Setting", description: "Configure operational rules and platform defaults.",
    columns: [
      { key: "key", label: "Setting", secondary: "description" },
      { key: "value", label: "Value" },
      { key: "updatedAt", label: "Last updated", kind: "date" },
    ], hidden: technical,
  },
  "audit-logs": {
    title: "Audit logs", singular: "Audit event", description: "Review security-sensitive administrative activity.",
    columns: [
      { key: "createdAt", label: "Time", kind: "date" },
      { key: "adminName", label: "Administrator" },
      { key: "action", label: "Action", kind: "status" },
      { key: "module", label: "Area" },
      { key: "ipAddress", label: "IP address" },
    ], hidden: [...technical, "oldValue", "newValue"],
  },
};

export function presentation(resource: string): ResourcePresentation {
  return presentations[resource] ?? {
    title: resource.split("-").map((part) => part[0]?.toUpperCase() + part.slice(1)).join(" "),
    singular: "Record",
    description: "Review and manage operational records.",
    columns: [],
    hidden: technical,
  };
}
