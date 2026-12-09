package com.jobify.linkedin;

import com.jobify.profile.Profile;
import com.jobify.profile.ProfileService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rule-based extraction of HR email, HR name and role from the text of a LinkedIn job post
 * that the user copied and pasted. No network calls; nothing is fetched from LinkedIn.
 */
@Component
public class LinkedInPostExtractor {

    static final String DEFAULT_HR_NAME = "Hiring Team";

    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    // "priya [at] acme [dot] com", "priya(at)acme(dot)com", "priya at acme dot com"
    private static final Pattern OBFUSCATED_AT = Pattern.compile(
            "\\s*(?:\\[at]|\\(at\\)|\\{at}|\\s+at\\s+)\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern OBFUSCATED_DOT = Pattern.compile(
            "\\s*(?:\\[dot]|\\(dot\\)|\\{dot}|\\s+dot\\s+)\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern OBFUSCATED_EMAIL = Pattern.compile(
            "[A-Za-z0-9._%+-]+\\s*(?:\\[at]|\\(at\\)|\\{at})\\s*[A-Za-z0-9-]+"
                    + "(?:\\s*(?:\\[dot]|\\(dot\\)|\\{dot}|\\.)\\s*[A-Za-z0-9-]+)+",
            Pattern.CASE_INSENSITIVE);

    private static final List<Pattern> ROLE_PATTERNS = List.of(
            Pattern.compile("(?im)^\\s*(?:role|position|job\\s*title|designation|opening)\\s*[:\\-–]\\s*(.+)$"),
            Pattern.compile("(?i)\\bwe(?:'re| are)\\s+hiring\\s*(?:for|:|-|–)?\\s*(?:an?\\s+)?([^\\n!.,|]+)"),
            Pattern.compile("(?i)\\bhiring\\s+(?:for\\s+)?(?:an?\\s+)?([^\\n!.,|]+)"),
            Pattern.compile("(?i)\\blooking\\s+for\\s+(?:an?\\s+|experienced\\s+|talented\\s+)*([^\\n!.,|]+)")
    );

    private static final Pattern ROLE_KEYWORD = Pattern.compile(
            "(?i)\\b(developer|engineer|architect|sde|programmer|lead|analyst|consultant)\\b");

    // Cut a captured role at the first of these (location, experience, company, etc.)
    private static final Pattern ROLE_TAIL = Pattern.compile(
            "(?i)\\s*(?:\\(|\\bat\\b|\\bwith\\b|\\bin\\b|\\bfor\\b|\\bfrom\\b|\\bwho\\b|\\bhaving\\b"
                    + "|\\bto\\s+join\\b|\\bexp\\b|\\bexperience\\b|\\d+\\s*\\+?\\s*(?:-\\s*\\d+\\s*)?(?:yrs|years)"
                    + "|[–—|:;#@]|\\s-\\s|\\s{2,}).*$");

    private static final Pattern SIGN_OFF = Pattern.compile(
            "(?im)^\\s*(?:regards|best regards|warm regards|thanks|thanks & regards|thank you|cheers)\\s*,?\\s*$");

    private static final Pattern PERSON_NAME = Pattern.compile(
            "^[A-Z][a-zA-Z'.]+(?:\\s+[A-Z][a-zA-Z'.]+){1,3}$");

    private static final Set<String> NOT_A_NAME = Set.of(
            "feed post", "job description", "we are hiring", "we're hiring", "hiring alert",
            "key skills", "skills required", "job location", "work mode", "apply now", "send resume",
            "talent acquisition", "human resources", "hiring team", "immediate joiner", "immediate joiners");

    private static final Set<String> GENERIC_MAILBOXES = Set.of(
            "careers", "career", "jobs", "job", "hr", "hiring", "recruitment", "recruiting",
            "talent", "info", "contact", "resume", "resumes", "cv", "apply", "team", "admin", "noreply", "no-reply");

    private static final Pattern JOB_ID = Pattern.compile(
            "(?i)\\b(?:job\\s*id|job\\s*code|req(?:uisition)?\\s*(?:id|no)|ref(?:erence)?\\s*(?:no|id|code))"
                    + "\\s*[:#.\\-]?\\s*((?=[A-Za-z\\-_/]*\\d)[A-Za-z0-9][A-Za-z0-9\\-_/]{1,30})");

    private static final Pattern COMPANY_LINE = Pattern.compile(
            "(?im)^\\s*(?:company|organi[sz]ation|client)\\s*[:\\-–]\\s*(.+)$");

    // "Talent Acquisition at Acme Payments", "Hiring for Java Dev @ Acme"
    private static final Pattern AT_COMPANY = Pattern.compile(
            "(?:\\b[Aa]t|@)\\s+([A-Z][A-Za-z0-9&.'\\-]*(?:\\s+[A-Z][A-Za-z0-9&.'\\-]*){0,3})");

    private static final Pattern HR_HEADLINE = Pattern.compile(
            "(?i)\\b(?:talent|recruit|hr\\b|human resources|hiring|people)");

    private static final Pattern INSTRUCTION = Pattern.compile(
            "(?i)\\b(?:subject|mention|notice\\s*period|ctc|current\\s*salary|expected\\s*salary"
                    + "|only\\s+immediate|apply\\s+(?:via|through|on)|share\\s+your\\s+(?:linkedin|github|portfolio))");

    // Common tech words looked for in posts, in addition to the candidate's own skills.
    private static final List<String> COMMON_SKILLS = List.of(
            "Java", "Spring Boot", "Spring", "Hibernate", "Microservices", "REST", "Kafka", "RabbitMQ", "Redis",
            "PostgreSQL", "MySQL", "MongoDB", "SQL", "AWS", "GCP", "Azure", "Docker", "Kubernetes", "CI/CD",
            "Jenkins", "Git", "Maven", "Gradle", "JUnit", "Python", "Go", "Node.js", "React", "Angular",
            "System Design", "Payments", "UPI", "Lending", "FinTech");

    private final ProfileService profileService;

    public LinkedInPostExtractor(ProfileService profileService) {
        this.profileService = profileService;
    }

    private List<String> mySkills() {
        return profileService.find().map(Profile::skills).orElse(List.of());
    }

    public ExtractedPost extract(String text) {
        String normalized = text == null ? "" : text.replace("\r\n", "\n").replace('\u00a0', ' ');

        List<String> emails = findEmails(normalized);
        String hrEmail = emails.isEmpty() ? null : emails.get(0);
        List<String> otherEmails = emails.size() > 1 ? emails.subList(1, emails.size()) : List.of();

        String role = findRole(normalized);
        String hrName = findHrName(normalized, hrEmail);
        String company = findCompany(normalized);
        // Don't count words of the company's name ("Acme Payments") as skills the post asks for.
        List<String> skills = findSkills(company == null ? normalized : normalized.replace(company, " "));

        List<String> warnings = new ArrayList<>();
        if (hrEmail == null) {
            warnings.add("No email found in the post. The poster may want applications via DM or a link instead.");
        }
        if (role == null) {
            warnings.add("Couldn't detect the role. Type it in before sending.");
        }
        if (DEFAULT_HR_NAME.equals(hrName)) {
            warnings.add("Couldn't detect the HR's name, so the mail will start with \"Dear Hiring Team\".");
        }
        return new ExtractedPost(hrEmail, hrName, role, new ArrayList<>(otherEmails),
                company, skills, findInstructions(normalized), findJobId(normalized),
                null, fitParagraph(skills), warnings);
    }

    String findJobId(String text) {
        Matcher matcher = JOB_ID.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    String findCompany(String text) {
        Matcher explicit = COMPANY_LINE.matcher(text);
        if (explicit.find()) {
            String company = stripDecorations(explicit.group(1));
            if (company.length() >= 2 && company.length() <= 60) {
                return company;
            }
        }
        // The poster's headline near the top, e.g. "Talent Acquisition at Acme Payments"
        List<String> lines = text.lines().map(LinkedInPostExtractor::stripDecorations).toList();
        for (String line : lines.subList(0, Math.min(6, lines.size()))) {
            if (HR_HEADLINE.matcher(line).find()) {
                Matcher at = AT_COMPANY.matcher(line);
                if (at.find()) {
                    return at.group(1).replaceAll("[.\\s]+$", "");
                }
            }
        }
        return null;
    }

    List<String> findSkills(String text) {
        Set<String> candidates = new LinkedHashSet<>(mySkills());
        candidates.addAll(COMMON_SKILLS);
        List<String> found = new ArrayList<>();
        for (String skill : candidates) {
            Pattern word = Pattern.compile("(?i)(?<![A-Za-z0-9])" + Pattern.quote(skill) + "(?![A-Za-z0-9])");
            boolean covered = found.stream().anyMatch(f -> f.toLowerCase(Locale.ROOT).contains(skill.toLowerCase(Locale.ROOT)));
            if (!covered && word.matcher(text).find()) {
                found.add(skill);
            }
        }
        return found.size() > 12 ? found.subList(0, 12) : found;
    }

    List<String> findInstructions(String text) {
        List<String> found = new ArrayList<>();
        for (String line : text.split("\n")) {
            String clean = stripDecorations(line);
            if (clean.length() >= 8 && clean.length() <= 200 && INSTRUCTION.matcher(clean).find()) {
                found.add(clean);
                if (found.size() == 4) {
                    break;
                }
            }
        }
        return found;
    }

    /** A short, factual line naming post skills the candidate actually lists in their profile. */
    String fitParagraph(List<String> postSkills) {
        Set<String> mine = new java.util.HashSet<>();
        mySkills().forEach(skill -> mine.add(skill.toLowerCase(Locale.ROOT)));
        List<String> matched = postSkills.stream()
                .filter(skill -> mine.contains(skill.toLowerCase(Locale.ROOT)))
                .limit(4)
                .toList();
        if (matched.isEmpty()) {
            return null;
        }
        String list = matched.size() == 1
                ? matched.get(0)
                : String.join(", ", matched.subList(0, matched.size() - 1)) + " and " + matched.get(matched.size() - 1);
        return "I noticed you're looking for experience with " + list
                + ", which is a core part of my day-to-day backend work.";
    }

    List<String> findEmails(String text) {
        Set<String> found = new LinkedHashSet<>();
        Matcher plain = EMAIL.matcher(text);
        while (plain.find()) {
            found.add(cleanEmail(plain.group()));
        }
        Matcher obfuscated = OBFUSCATED_EMAIL.matcher(text);
        while (obfuscated.find()) {
            String candidate = OBFUSCATED_DOT.matcher(
                    OBFUSCATED_AT.matcher(obfuscated.group()).replaceAll("@")).replaceAll(".");
            candidate = candidate.replaceAll("\\s+", "");
            if (EMAIL.matcher(candidate).matches()) {
                found.add(cleanEmail(candidate));
            }
        }
        found.removeIf(email -> email.endsWith("@linkedin.com") || email.endsWith(".png") || email.endsWith(".jpg"));
        return new ArrayList<>(found);
    }

    private static String cleanEmail(String email) {
        return email.replaceAll("\\.+$", "").toLowerCase(Locale.ROOT);
    }

    String findRole(String text) {
        for (Pattern pattern : ROLE_PATTERNS) {
            Matcher matcher = pattern.matcher(text);
            while (matcher.find()) {
                String role = cleanRole(matcher.group(1));
                if (role != null) {
                    return role;
                }
            }
        }
        // Fallback: a short line that mentions a typical job keyword, e.g. "Java Backend Developer"
        for (String line : text.split("\n")) {
            String candidate = stripDecorations(line);
            if (candidate.length() <= 60 && ROLE_KEYWORD.matcher(candidate).find()) {
                String role = cleanRole(candidate);
                if (role != null) {
                    return role;
                }
            }
        }
        return null;
    }

    private static String cleanRole(String raw) {
        if (raw == null) {
            return null;
        }
        String role = stripDecorations(raw);
        role = ROLE_TAIL.matcher(role).replaceFirst("").trim();
        role = role.replaceAll("(?i)^(?:a|an|the)\\s+", "").replaceAll("[\\s.,!*]+$", "");
        if (role.length() < 3 || role.length() > 60 || !role.matches(".*[A-Za-z].*")) {
            return null;
        }
        // "hiring for multiple roles" / "looking for candidates" etc. are not roles
        if (role.matches("(?i)(?:multiple|several|various|immediate|candidates?|people|talent|someone|you|our team).*")) {
            return null;
        }
        if (role.split("\\s+").length > 6) {
            return null;
        }
        return role;
    }

    /** Remove emoji, bullets, hashtags and markdown-ish symbols around a line. */
    private static String stripDecorations(String value) {
        return value
                .replaceAll("[\\p{So}\\p{Cs}\\p{Sk}\\uFE0F\\u200D]", " ")
                .replaceAll("#(\\w+)", "$1")
                .replaceAll("^[\\s•*\\-–>]+", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    String findHrName(String text, String hrEmail) {
        List<String> lines = text.lines().map(LinkedInPostExtractor::stripDecorations).toList();

        // 1. Sign-off: "Regards,\nPriya Sharma"
        Matcher signOff = SIGN_OFF.matcher(text);
        if (signOff.find()) {
            String after = text.substring(signOff.end());
            for (String line : after.lines().map(LinkedInPostExtractor::stripDecorations).toList()) {
                if (line.isEmpty()) {
                    continue;
                }
                if (looksLikeName(line)) {
                    return line;
                }
                break;
            }
        }

        // 2. Copied posts usually start with the poster's name, e.g. "Priya Sharma\n• 2nd\nTalent Acquisition"
        for (String line : lines.subList(0, Math.min(4, lines.size()))) {
            String candidate = line.replaceAll("(?i)\\s*(?:•|·)?\\s*(?:1st|2nd|3rd\\+?|following|verified)\\s*$", "").trim();
            if (looksLikeName(candidate)) {
                return candidate;
            }
        }

        // 3. Personal-looking email such as priya.sharma@acme.com
        if (hrEmail != null) {
            String local = hrEmail.substring(0, hrEmail.indexOf('@'));
            String[] parts = local.split("[._-]");
            if (parts.length >= 2 && parts.length <= 3
                    && !GENERIC_MAILBOXES.contains(parts[0])
                    && java.util.Arrays.stream(parts).allMatch(part -> part.matches("[a-z]{2,}"))) {
                return String.join(" ", java.util.Arrays.stream(parts).map(LinkedInPostExtractor::capitalize).toList());
            }
        }
        return DEFAULT_HR_NAME;
    }

    private static boolean looksLikeName(String line) {
        return PERSON_NAME.matcher(line).matches()
                && !NOT_A_NAME.contains(line.toLowerCase(Locale.ROOT))
                && !ROLE_KEYWORD.matcher(line).find()
                && !line.toLowerCase(Locale.ROOT).contains("hiring");
    }

    private static String capitalize(String value) {
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
