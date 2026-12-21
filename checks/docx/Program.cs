using System.IO.Compression;
using DocumentFormat.OpenXml.Packaging;
using DocumentFormat.OpenXml.Validation;
using DocumentFormat.OpenXml.Wordprocessing;

// Optional independent reader for generated fixtures. This project is only
// a build check and is never linked to an app or invoked by an export.
if (args.Length == 0)
    throw new ArgumentException("Supply one or more exported DOCX paths.");

if (args is ["--compare", var left, var right])
{
    var paths = new List<string>();
    foreach (string name in new[] { "sourced.docx", "offline.docx" })
    {
        string windows = Path.Combine(left, name);
        string android = Path.Combine(right, name);
        using var first = ZipFile.OpenRead(windows);
        using var second = ZipFile.OpenRead(android);
        if (first.Entries.Count != 5 || second.Entries.Count != 5)
            throw new InvalidDataException("Expected exactly five OOXML parts.");
        foreach (var part in first.Entries)
        {
            var peer = second.GetEntry(part.FullName)
                ?? throw new InvalidDataException($"Missing part {part.FullName}");
            using var a = part.Open();
            using var b = peer.Open();
            using var bytes = new MemoryStream();
            a.CopyTo(bytes);
            using var other = new MemoryStream();
            b.CopyTo(other);
            if (!bytes.ToArray().AsSpan().SequenceEqual(other.ToArray()))
                throw new InvalidDataException($"Different content in {name} / {part.FullName}");
        }
        Console.WriteLine($"{name} matches across platforms in all five parts.");
        paths.Add(windows);
        paths.Add(android);
    }
    args = paths.ToArray();
}

foreach (var path in args)
{
    using var doc = WordprocessingDocument.Open(path, false);
    var main = doc.MainDocumentPart ?? throw new InvalidDataException("Missing main part.");
    var body = main.Document.Body ?? throw new InvalidDataException("Missing document body.");
    var errors = new OpenXmlValidator().Validate(doc).ToArray();
    var links = main.HyperlinkRelationships.ToDictionary(rel => rel.Id);
    var used = body.Descendants<Hyperlink>().Select(link => link.Id?.Value ?? "").ToArray();
    Console.WriteLine($"{Path.GetFileName(path)}  {body.Elements<Paragraph>().Count()} paragraphs, " +
        $"{used.Length} hyperlinks, {errors.Length} validation issues");
    foreach (var error in errors)
        Console.Error.WriteLine($"{error.Path?.XPath}  {error.Description}");
    if (errors.Length > 0) Environment.ExitCode = 1;

    if (used.Length != links.Count || used.Distinct().Count() != used.Length ||
        used.Any(id => !links.TryGetValue(id, out var link) || !link.IsExternal ||
            !link.Uri.IsAbsoluteUri || link.Uri.Scheme is not ("http" or "https")))
        throw new InvalidDataException("Unexpected hyperlink relationship.");
}
