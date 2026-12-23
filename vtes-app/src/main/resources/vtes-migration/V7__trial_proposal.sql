-- A trial can be of a change nobody has saved (trials.StoredTrial): what it changes in the version, for people
ALTER TABLE deck_trials ADD COLUMN proposal varchar(2000);
