/** Stable screen key for the audit trail (never rename or translate once released). */
export const FOOD_ADMIN_SCREEN_KEY = 'food.admin';

/** Screen permission key (mapped to privilege codes in rou-shared-lib's rou-privilege-map.ts). */
export const FOOD_ADMIN_PERMISSION = 'view_food_admin';

/** Where the food admin portal (a native-federation remote of food-delivery-platform/admin-web) is mounted in Rider_Web. */
export const FOOD_ADMIN_ROUTE = '/food';

/** Federation names of the remote: its name in federation.manifest.json and the module key it exposes. */
export const FOOD_REMOTE_NAME = 'railcab-food';
export const FOOD_REMOTE_EXPOSED_MODULE = './FoodRoutes';
