-- pw-drakel creates the actualisation in Lifecare and records it on the errand, so careM no longer marks that an
-- attempt went to Lifecare before it was recorded.

ALTER TABLE `errand_financial_assistance`
  DROP COLUMN `actualisation_requested_at`;
