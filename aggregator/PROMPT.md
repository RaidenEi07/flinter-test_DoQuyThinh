Here is my plan:
1. Core Object
- Read and aggregate data: Read the ad_data.csv file (1GB) containing the ad campaign history.
- Group by campaign_id: For each campaign, you must calculate the total of the following metrics:
    + total_impressions
    + total_clicks
    + total_spend
    + total_conversions

- Calculate the secondary metrics:
    + CTR (Click-Through Rate) = total_clicks / total_impressions
    + CPA (Cost Per Action) = total_spend / total_conversions (Note: If total_conversions = 0, ignore or leave the CPA as null).

2. Purpose:
- Program must generate two new CSV files:
    + top10_ctr.csv: A list of the top 10 campaigns with the highest CTR.
    + top10_cpa.csv: A list of the top 10 campaigns with the lowest CPA (excluding campaigns with zero conversions).
    + Output column format: campaign_id, total_impressions, total_clicks, total_spend, total_conversions, CTR, CPA.

3. Technical Requirements & Optimization (Most Important Section)
- Suggested Approach: Instead of loading the entire file, you should read the file line by line (e.g., using BufferedReader or Files.lines() in conjunction with the Stream API in Java). While reading each line, accumulate the values ​​into a temporary data structure (such as HashMap<String, CampaignData>).

Start building the project for me and divide it into several phases; I will personally review each phase before implementation.