package com.supernova.launcher.k4cher.campo.reading

import java.io.StringReader
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants
import javax.xml.stream.XMLStreamReader

// The JDK's StAX parser seen through FeedXml, for the feed tests: Android's
// own pull parser is a stub off the device.
class StaxFeedXml(xml: String) : FeedXml {

    private val reader: XMLStreamReader = XMLInputFactory.newInstance().apply {
        setProperty(XMLInputFactory.IS_COALESCING, true)
        setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true)
        setProperty(XMLInputFactory.SUPPORT_DTD, false)
    }.createXMLStreamReader(StringReader(xml))

    override fun next(): Int {
        var mapped: Int? = null
        while (mapped == null) {
            mapped = if (reader.hasNext()) map(reader.next()) else FeedXml.DONE
        }
        return mapped
    }

    private fun map(event: Int): Int? = when (event) {
        XMLStreamConstants.START_ELEMENT -> FeedXml.START
        XMLStreamConstants.END_ELEMENT -> FeedXml.END
        XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA, XMLStreamConstants.SPACE -> FeedXml.TEXT
        else -> null
    }

    override val name: String get() = reader.localName

    override val text: String get() = reader.text

    override fun attribute(name: String): String? = reader.getAttributeValue(null, name)
}
