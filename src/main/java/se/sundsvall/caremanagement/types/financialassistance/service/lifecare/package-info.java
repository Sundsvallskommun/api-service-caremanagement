/**
 * The errand's Lifecare surface: careM's own connection to Lifecare via lifecare-integrator, through which it reads and
 * writes
 * on the caseworker's action in Draken. Draken's backend has no Lifecare connection; it forwards the caseworker's
 * actions to the errand's /lifecare routes.
 *
 * <p>
 * Every call derives its Lifecare keys from the errand (the insats id, the applicant, the linked calculation, decision
 * and payments) rather than taking them from the caller, and links what it created back onto the errand in the same
 * request. lifecare-integrator logs each access, with the caseworker as X-Sent-By and the errand as X-Reference.
 * </p>
 */
package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;
