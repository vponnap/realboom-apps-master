/** Wire shape of GET /train/admin/travel-users (saved passengers; read-only). */
export interface TravelUserAdmin {
  id: number;
  userId: string;
  ownerName: string | null;
  ownerPhone: string | null;
  fullName: string;
  age: number | null;
  gender: string | null;
  berthPreference: string | null;
  nationality: string | null;
  passengerFoodChoice: string | null;
  passengerBedrollChoice: boolean;
  childBerthFlag: boolean;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface TravelUserFilter {
  /** Server values: All, Male, Female or Other (blank = All). */
  gender: string;
  query: string;
}
