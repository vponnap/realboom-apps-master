/** Body of `PUT /agent/customers/{userId}/preference` (the fields the screen offers). */
export interface PreferenceInput {
  minAge: number;
  maxAge: number;
  minHeightCm: number | null;
  maxHeightCm: number | null;
  preferredCommunities: string[];
  preferredLocations: string[];
  preferredEducation: string[];
  preferredProfessions: string[];
}
